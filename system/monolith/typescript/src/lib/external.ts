import { TaskCancelledError } from 'cockatiel';
import type Decimal from 'decimal.js';
import { z } from 'zod';
import { envOrDefault } from './env';
import { logger } from './logger';
import { CARRIER_SHIPMENT_STATUSES } from './order-status';
import { HttpStatusError, callIdempotent, callNonIdempotent } from './resilience';

const ERP_API_URL = () => envOrDefault('ERP_API_URL', 'http://localhost:9001/erp');
const CLOCK_API_URL = () => envOrDefault('CLOCK_API_URL', 'http://localhost:9001/clock');
const TAX_API_URL = () => envOrDefault('TAX_API_URL', 'http://localhost:9001/tax');
const PAYMENT_API_URL = () => envOrDefault('PAYMENT_API_URL', 'http://localhost:9001/payment');
const CARRIER_API_URL = () => envOrDefault('CARRIER_API_URL', 'http://localhost:9001/carrier');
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

// Any other status is a malformed response.
const carrierShipmentStatusSchema = z.enum(CARRIER_SHIPMENT_STATUSES);

// The column that stores the tracking number holds no more.
const MAX_TRACKING_NUMBER_LENGTH = 255;

// A new shipment always has a tracking number; a shipment that is read back always has a status.
const createdShipmentSchema = z.object({
  trackingNumber: z.string().regex(/\S/, 'must not be blank').max(MAX_TRACKING_NUMBER_LENGTH),
  status: carrierShipmentStatusSchema.nullish(),
});
const shipmentSchema = z.object({
  trackingNumber: z.string().nullish(),
  status: carrierShipmentStatusSchema,
});

export interface ErpProductImage {
  content: Buffer;
  contentType: string;
}

export type ErpProductDetails = z.infer<typeof productDetailsSchema>;
export type ErpPromotionDetails = z.infer<typeof promotionDetailsSchema>;
export type TaxDetails = z.infer<typeof taxDetailsSchema>;
export type PaymentResult = z.infer<typeof paymentResultSchema>;
export type CarrierShipmentStatus = z.infer<typeof carrierShipmentStatusSchema>;
export type CreatedShipment = z.infer<typeof createdShipmentSchema>;
export type Shipment = z.infer<typeof shipmentSchema>;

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

/** What the carrier was asked for. */
export type CarrierOperation = 'shipping' | 'tracking';

/**
 * The carrier could not answer: it is unreachable, timed out, or returned an error status or an answer
 * that cannot be used. The operation says what it was asked for, which decides what the client is told.
 */
export class CarrierUnavailableError extends Error {
  constructor(
    readonly operation: CarrierOperation,
    message: string,
    options?: ErrorOptions
  ) {
    super(message, options);
    this.name = 'CarrierUnavailableError';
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

/**
 * Asks the carrier to ship the order and returns the shipment, which always has a tracking number. The order
 * number is the Idempotency-Key, so asking again for the same order answers with the same shipment. A request
 * that times out is therefore repeated once, to learn the tracking number. No usable answer (unreachable, timed
 * out twice, any status but 201, a body that cannot be read or names no usable tracking number, an open
 * breaker) is a CarrierUnavailableError.
 */
export async function createShipment(orderNumber: string): Promise<CreatedShipment> {
  const url = `${CARRIER_API_URL()}/api/shipments`;
  const create = () =>
    callNonIdempotent('carrier', async (signal) => {
      const response = await fetch(url, {
        method: 'POST',
        cache: 'no-store',
        signal,
        headers: { 'Content-Type': 'application/json', 'Idempotency-Key': orderNumber },
        body: JSON.stringify({ orderNumber }),
      });
      if (response.status !== 201) {
        throw new HttpStatusError(`Carrier API returned status ${response.status}`, response.status);
      }
      return parseResponse(response, createdShipmentSchema, 'created shipment');
    });
  try {
    try {
      return await create();
    } catch (error) {
      if (!isTimeout(error)) {
        throw error;
      }
      logger.warn(`Creating the shipment for order ${orderNumber} timed out, asking the carrier once more`, error);
      return await create();
    }
  } catch (error) {
    const reason = error instanceof Error ? error.message : String(error);
    throw new CarrierUnavailableError('shipping', `Failed to create a shipment at URL: ${url}. ${reason}`, {
      cause: error,
    });
  }
}

/** Cancels a shipment at the carrier. Only the status of the answer is read: anything but 200 throws. */
export async function cancelShipment(trackingNumber: string): Promise<void> {
  const url = `${CARRIER_API_URL()}/api/shipments/${encodeURIComponent(trackingNumber)}/cancel`;
  await callNonIdempotent('carrier', async (signal) => {
    const response = await fetch(url, { method: 'POST', cache: 'no-store', signal });
    if (response.status !== 200) {
      throw new HttpStatusError(`Carrier API returned status ${response.status} at URL: ${url}`, response.status);
    }
  });
}

function isTimeout(error: unknown): boolean {
  return (
    error instanceof TaskCancelledError ||
    (error instanceof Error && (error.name === 'AbortError' || error.name === 'TimeoutError'))
  );
}

/**
 * The shipment as the carrier reports it now, always with a status. No usable answer (unreachable, an error
 * status, a tracking number it does not know, a body that cannot be read, an open breaker) is a
 * CarrierUnavailableError.
 */
export async function getShipment(trackingNumber: string): Promise<Shipment> {
  const url = `${CARRIER_API_URL()}/api/shipments/${encodeURIComponent(trackingNumber)}`;
  try {
    return await callIdempotent('carrier', async (signal) => {
      const response = await fetchExternal(url, signal);
      if (response.status !== 200) {
        throw new HttpStatusError(`Carrier API returned status ${response.status}`, response.status);
      }
      return parseResponse(response, shipmentSchema, 'shipment');
    });
  } catch (error) {
    const reason = error instanceof Error ? error.message : String(error);
    throw new CarrierUnavailableError('tracking', `Failed to fetch a shipment from URL: ${url}. ${reason}`, {
      cause: error,
    });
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
