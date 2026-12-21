import type Decimal from 'decimal.js';
import { z } from 'zod';
import { envOrDefault } from './env';
import { HttpStatusError, callIdempotent, callNonIdempotent } from './resilience';

const ERP_API_URL = () => envOrDefault('ERP_API_URL', 'http://localhost:9001/erp');
const CLOCK_API_URL = () => envOrDefault('CLOCK_API_URL', 'http://localhost:9001/clock');
const TAX_API_URL = () => envOrDefault('TAX_API_URL', 'http://localhost:9001/tax');
const PAYMENT_API_URL = () => envOrDefault('PAYMENT_API_URL', 'http://localhost:9001/payment');
const EXTERNAL_SYSTEM_MODE = () => envOrDefault('EXTERNAL_SYSTEM_MODE', 'real');

// Only the fields the monolith uses are required; anything else in the response is ignored.
const timeSchema = z.object({ time: z.iso.datetime({ offset: true }) });

// ERP product JSON: {id, title, description, price, category, brand, imageUrl}. Order placement needs only the price;
// the catalog endpoints pass the descriptive fields through.
const productDetailsSchema = z.object({
  id: z.string().nullish(),
  title: z.string().nullish(),
  description: z.string().nullish(),
  price: z.number(),
  category: z.string().nullish(),
  brand: z.string().nullish(),
  // Where the ERP serves the product photo: a path on the ERP (e.g. /erp/images/HP-15.jpg) or an absolute URL.
  // nullish, not optional: a product without a photo may come back as "imageUrl": null (the Java test kit's WireMock
  // stub serializes nulls), and rejecting it would turn every product lookup into "ERP unavailable".
  imageUrl: z.string().nullish(),
  // Units the ERP has in stock; nullish because the ERP may leave it out or send null.
  availableQuantity: z.number().int().nullish(),
});

const productListSchema = z.array(productDetailsSchema);

const promotionDetailsSchema = z.object({ promotionActive: z.boolean(), discount: z.number() });

const taxDetailsSchema = z.object({ taxRate: z.number() });

// The payment provider's answer: APPROVED with a payment reference, or DECLINED with a reason.
const paymentResultSchema = z.object({
  status: z.string(),
  paymentReference: z.string().nullish(),
  amount: z.number().nullish(),
  reason: z.string().nullish(),
});

export interface ErpProductImage {
  content: Buffer;
  contentType: string;
}

export type ErpProductDetails = z.infer<typeof productDetailsSchema>;
export type ErpPromotionDetails = z.infer<typeof promotionDetailsSchema>;
export type TaxDetails = z.infer<typeof taxDetailsSchema>;
export type PaymentResult = z.infer<typeof paymentResultSchema>;

export const PAYMENT_APPROVED = 'APPROVED';

/**
 * The ERP could not answer: it is unreachable, timed out, returned an error status or a malformed
 * response. A product the ERP reports as missing (404) is not this; that is a validation failure.
 */
export class ErpUnavailableError extends Error {
  constructor(message: string, options?: ErrorOptions) {
    super(message, options);
    this.name = 'ErpUnavailableError';
  }
}

/**
 * The payment provider could not answer: it is unreachable, timed out, returned an error status or a
 * malformed response. A declined payment is not this; it is an answer.
 */
export class PaymentUnavailableError extends Error {
  constructor(message: string, options?: ErrorOptions) {
    super(message, options);
    this.name = 'PaymentUnavailableError';
  }
}

export async function getCurrentTime(): Promise<Date> {
  const mode = EXTERNAL_SYSTEM_MODE();
  if (mode === 'real') {
    return new Date();
  } else if (mode === 'stub') {
    return getStubTime();
  } else {
    throw new Error(`Unknown external system mode: ${mode}`);
  }
}

async function getStubTime(): Promise<Date> {
  const data = await callIdempotent('clock', async (signal) => {
    const response = await fetchExternal(`${CLOCK_API_URL()}/api/time`, signal);
    if (!response.ok) {
      throw new HttpStatusError(`Failed to fetch current time: ${response.status}`, response.status);
    }
    return parseResponse(response, timeSchema, 'current time');
  });
  return new Date(data.time);
}

export async function getPromotionDetails(): Promise<ErpPromotionDetails> {
  return fromErp(async (signal) => {
    const response = await fetchExternal(`${ERP_API_URL()}/api/promotion`, signal);
    if (!response.ok) {
      throw new HttpStatusError(`Failed to fetch promotion details: ${response.status}`, response.status);
    }
    return parseResponse(response, promotionDetailsSchema, 'promotion details');
  });
}

export async function getProductDetails(sku: string): Promise<ErpProductDetails | null> {
  return fromErp(async (signal) => {
    const response = await fetchExternal(`${ERP_API_URL()}/api/products/${encodeURIComponent(sku)}`, signal);
    if (response.status === 404) {
      return null;
    }
    if (!response.ok) {
      throw new HttpStatusError(`Failed to fetch product details: ${response.status}`, response.status);
    }
    return parseResponse(response, productDetailsSchema, 'product details');
  });
}

export async function getProducts(): Promise<ErpProductDetails[]> {
  return fromErp(async (signal) => {
    const response = await fetchExternal(`${ERP_API_URL()}/api/products`, signal);
    if (!response.ok) {
      throw new HttpStatusError(`Failed to fetch products: ${response.status}`, response.status);
    }
    return parseResponse(response, productListSchema, 'product list');
  });
}

// imageUrl is the ERP's own reference (a path such as /erp/images/HP-15.jpg, or an absolute URL); it is resolved
// against the ERP base URL, so the photo always comes from the ERP we are configured for. Null when the ERP has no such image.
export async function getProductImage(imageUrl: string): Promise<ErpProductImage | null> {
  const url = new URL(imageUrl, ERP_API_URL()).toString();
  return fromErp(async (signal) => {
    const response = await fetchExternal(url, signal);
    if (response.status === 404) {
      return null;
    }
    if (!response.ok) {
      throw new HttpStatusError(`Failed to fetch product image: ${response.status}`, response.status);
    }
    return {
      content: Buffer.from(await response.arrayBuffer()),
      contentType: response.headers.get('content-type') ?? 'application/octet-stream',
    };
  });
}

// Every ERP call runs through the ERP's timeout/retry/breaker policy. Any failure to get an answer
// (network error, timeout, error status, malformed body, open breaker) surfaces as
// ErpUnavailableError, keeping the original error as its cause.
async function fromErp<T>(call: (signal: AbortSignal) => Promise<T>): Promise<T> {
  try {
    return await callIdempotent('erp', call);
  } catch (error) {
    const reason = error instanceof Error ? error.message : String(error);
    throw new ErpUnavailableError(`ERP unavailable: ${reason}`, { cause: error });
  }
}

export async function getTaxDetails(country: string): Promise<TaxDetails | null> {
  return callIdempotent('tax', async (signal) => {
    const response = await fetchExternal(`${TAX_API_URL()}/api/countries/${encodeURIComponent(country)}`, signal);
    if (response.status === 404) {
      return null;
    }
    if (!response.ok) {
      throw new HttpStatusError(
        `Failed to fetch tax details for country ${country}: ${response.status}`,
        response.status
      );
    }
    return parseResponse(response, taxDetailsSchema, `tax details (country ${country})`);
  });
}

/**
 * Asks the payment provider to take `amount`. Approved and declined are both answers and are returned;
 * no answer (unreachable, an error status, a body that cannot be read, an open breaker) is a
 * PaymentUnavailableError. The token is passed on unchanged and never logged. A payment is a POST, so it
 * goes through the payment provider's breaker but is never retried.
 */
export async function pay(amount: Decimal, paymentToken: string): Promise<PaymentResult> {
  const url = `${PAYMENT_API_URL()}/api/payments`;
  try {
    return await callNonIdempotent('payment', async (signal) => {
      const response = await fetch(url, {
        method: 'POST',
        cache: 'no-store',
        signal,
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ amount: amount.toDecimalPlaces(2).toNumber(), paymentToken }),
      });
      if (response.status !== 200) {
        throw new HttpStatusError(`Payment API returned status ${response.status}`, response.status);
      }
      return parseResponse(response, paymentResultSchema, 'payment');
    });
  } catch (error) {
    const reason = error instanceof Error ? error.message : String(error);
    throw new PaymentUnavailableError(`Failed to take a payment at URL: ${url}. ${reason}`, { cause: error });
  }
}

function fetchExternal(url: string, signal: AbortSignal): Promise<Response> {
  return fetch(url, { cache: 'no-store', signal });
}

// A malformed response fails here, naming what was fetched, instead of as a TypeError further down.
async function parseResponse<T>(response: Response, schema: z.ZodType<T>, what: string): Promise<T> {
  const body: unknown = await response.json();
  const result = schema.safeParse(body);
  if (!result.success) {
    throw new Error(`Malformed ${what} response: ${z.prettifyError(result.error)}`, { cause: result.error });
  }
  return result.data;
}
