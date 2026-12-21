import { type NextRequest, NextResponse } from 'next/server';
import crypto from 'node:crypto';
import Decimal from 'decimal.js';
import {
  insertOrder,
  findAllOrders,
  countOrders,
  findCouponByCode,
  tryIncrementCouponUsage,
  type OrderFilter,
} from '@/lib/db';
import { ErpUnavailableError, PaymentUnavailableError, getCurrentTime, getProductDetails, getPromotionDetails, getTaxDetails } from '@/lib/external';
import { stockError } from '@/lib/stock';
import { parsePlaceOrderRequest } from '@/lib/validation';
import { PaymentDeclinedError, takePayment } from '@/lib/payment';
import {
  badRequestResponse,
  validationErrorResponse,
  generalValidationErrorResponse,
  erpUnavailableResponse,
  paymentUnavailableResponse,
  internalErrorResponse,
  unauthorizedResponse,
} from '@/lib/errors';
import { isRecord } from '@/lib/type-guards';
import { appendOrderPlaced } from '@/lib/outbox';
import { jsonResponseWithDecimals } from '@/lib/decimal-format';
import { resolveCaller } from '@/lib/auth/caller';
import { isPastEnd, pageEnvelope, resolvePage } from '@/lib/paging';
import {
  IDEMPOTENCY_KEY_HEADER,
  IDEMPOTENCY_KEY_REUSED,
  requestFingerprint,
  resolveIdempotencyKey,
} from '@/lib/idempotency';
import {
  findStoredAnswer,
  placeIdempotently,
  type IdempotencyScope,
  type StoredAnswer,
} from '@/lib/idempotent-order';

// Thrown inside the order transaction to roll it back (key row included) and answer with a response.
class OrderRejection extends Error {
  constructor(readonly response: NextResponse) {
    super('order rejected');
  }
}

function orderCreatedResponse(status: number, body: string): NextResponse {
  const { orderNumber } = JSON.parse(body) as { orderNumber: string };
  return new NextResponse(body, {
    status,
    headers: { 'Content-Type': 'application/json', Location: `/api/orders/${orderNumber}` },
  });
}

function storedAnswerResponse(answer: StoredAnswer): NextResponse {
  return answer.kind === 'replay'
    ? orderCreatedResponse(answer.status, answer.body)
    : generalValidationErrorResponse(IDEMPOTENCY_KEY_REUSED);
}

type CouponResolution =
  | { ok: true; discountRate: Decimal; appliedCouponCode: string | null }
  | { ok: false; response: NextResponse };

async function resolveCoupon(couponCode: string | null, now: Date): Promise<CouponResolution> {
  if (!couponCode) {
    return { ok: true, discountRate: new Decimal(0), appliedCouponCode: null };
  }

  const coupon = await findCouponByCode(couponCode);
  if (!coupon) {
    return couponError(`Coupon code ${couponCode} does not exist`);
  }
  if (coupon.valid_from && now < new Date(coupon.valid_from)) {
    return couponError(`Coupon code ${couponCode} is not yet valid`);
  }
  if (coupon.valid_to && now > new Date(coupon.valid_to)) {
    return couponError(`Coupon code ${couponCode} has expired`);
  }
  if (coupon.usage_limit !== null && coupon.used_count >= coupon.usage_limit) {
    return couponError(usageLimitExceededMessage(couponCode));
  }

  return { ok: true, discountRate: new Decimal(coupon.discount_rate), appliedCouponCode: couponCode };
}

function couponError(message: string): CouponResolution {
  return { ok: false, response: couponErrorResponse(message) };
}

function couponErrorResponse(message: string): NextResponse {
  return validationErrorResponse([{ field: 'couponCode', message }]);
}

function usageLimitExceededMessage(couponCode: string): string {
  return `Coupon code ${couponCode} has exceeded its usage limit`;
}

type NewOrder = Parameters<typeof insertOrder>[0];

// The key row, the coupon use (a conditional UPDATE, so concurrent orders cannot exceed the limit),
// the payment, the order and its OrderPlaced outbox event commit in one transaction; a rejection rolls
// all of them back.
async function persistOrder(
  scope: IdempotencyScope | null,
  responseBody: string,
  appliedCouponCode: string | null,
  paymentToken: string | null,
  order: NewOrder,
): Promise<NextResponse> {
  try {
    const outcome = await placeIdempotently(scope, { status: 201, body: responseBody }, async (db) => {
      if (appliedCouponCode && !(await tryIncrementCouponUsage(appliedCouponCode, db))) {
        throw new OrderRejection(couponErrorResponse(usageLimitExceededMessage(appliedCouponCode)));
      }
      // Last, once every check that can refuse the order has passed, and before the order is stored.
      // A declined payment rolls back the coupon use and the idempotency key with it: no order is placed.
      const paymentReference = await takePayment(order.totalPrice, paymentToken).catch((error: unknown) => {
        throw error instanceof PaymentDeclinedError
          ? new OrderRejection(generalValidationErrorResponse(error.message))
          : error;
      });
      await insertOrder({ ...order, paymentReference }, db);
      await appendOrderPlaced(db, {
        orderNumber: order.orderNumber,
        sku: order.sku,
        quantity: order.quantity,
        totalPrice: order.totalPrice.toFixed(2, Decimal.ROUND_HALF_UP),
        placedAt: order.orderTimestamp.toISOString(),
      });
    });
    return outcome.kind === 'placed' ? orderCreatedResponse(201, responseBody) : storedAnswerResponse(outcome);
  } catch (error) {
    if (error instanceof OrderRejection) {
      return error.response;
    }
    throw error;
  }
}

function isNewYearsEveBlackout(now: Date): boolean {
  return now.getUTCMonth() === 11 && now.getUTCDate() === 31 && now.getUTCHours() === 23 && now.getUTCMinutes() >= 59;
}

type PricedOrder =
  | {
    ok: true;
    unitPrice: Decimal;
    basePrice: Decimal;
    discountRate: Decimal;
    discountAmount: Decimal;
    subtotalPrice: Decimal;
    taxRate: Decimal;
    taxAmount: Decimal;
    totalPrice: Decimal;
    appliedCouponCode: string | null;
  }
  | { ok: false; response: NextResponse };

// Looks up the product, promotion, coupon and tax; money stays exact (Decimal) through the whole
// computation and is rounded once, on persist.
async function priceOrder(input: {
  sku: string;
  quantity: number;
  country: string;
  countryField: string;
  couponCode: string | null;
  now: Date;
}): Promise<PricedOrder> {
  const { sku, quantity, country, countryField, couponCode, now } = input;
  const product = await getProductDetails(sku);
  if (!product) {
    return { ok: false, response: validationErrorResponse([{ field: 'sku', message: `Product does not exist for SKU: ${sku}` }]) };
  }

  const stockFieldError = stockError(product.availableQuantity, quantity);
  if (stockFieldError) {
    return { ok: false, response: validationErrorResponse([stockFieldError]) };
  }

  const unitPrice = new Decimal(product.price);
  const promotion = await getPromotionDetails();
  const promotionFactor = new Decimal(promotion.promotionActive ? promotion.discount : 1);
  const basePrice = unitPrice.mul(quantity);
  const promotedPrice = basePrice.mul(promotionFactor);

  const couponResolution = await resolveCoupon(couponCode, now);
  if (!couponResolution.ok) {
    return couponResolution;
  }
  const { discountRate, appliedCouponCode } = couponResolution;
  const discountAmount = promotedPrice.mul(discountRate);
  const subtotalPrice = promotedPrice.sub(discountAmount);

  const taxDetails = await getTaxDetails(country);
  if (!taxDetails) {
    return { ok: false, response: validationErrorResponse([{ field: countryField, message: `Country does not exist: ${country}` }]) };
  }
  const taxRate = new Decimal(taxDetails.taxRate);
  const taxAmount = subtotalPrice.mul(taxRate);
  const totalPrice = subtotalPrice.add(taxAmount);

  return { ok: true, unitPrice, basePrice, discountRate, discountAmount, subtotalPrice, taxRate, taxAmount, totalPrice, appliedCouponCode };
}

export async function POST(request: NextRequest) {
  try {
    const caller = await resolveCaller(request);
    if (!caller) {
      return unauthorizedResponse('Authentication is required');
    }

    // Malformed JSON and non-object JSON (null, array, primitive) are both an invalid request format.
    const body: unknown = await request.json().catch(() => undefined);
    if (!isRecord(body)) {
      return badRequestResponse('Invalid request format');
    }

    const parsed = parsePlaceOrderRequest(body);
    if (!parsed.ok) {
      return validationErrorResponse(parsed.errors);
    }
    const { sku, quantity, shippingAddress } = parsed.value;
    const couponCode = parsed.value.couponCode ?? null;
    // With a shipping address the tax country is the address's; the top-level country is ignored.
    const country = shippingAddress ? shippingAddress.country : parsed.value.country;
    const countryField = shippingAddress ? 'shippingAddress.country' : 'country';

    // With an Idempotency-Key, a repeat of the same request inside 24 hours answers with the stored
    // response instead of placing a second order; the same key with a different request is rejected.
    const keyResolution = resolveIdempotencyKey(request.headers.get(IDEMPOTENCY_KEY_HEADER));
    if (!keyResolution.ok) {
      return validationErrorResponse(keyResolution.errors);
    }
    const scope: IdempotencyScope | null = keyResolution.key === null
      ? null
      : {
        owner: caller.subject ?? '',
        key: keyResolution.key,
        fingerprint: requestFingerprint({ sku, quantity, country: parsed.value.country, couponCode, shippingAddress }),
      };
    if (scope) {
      const stored = await findStoredAnswer(scope);
      if (stored) {
        return storedAnswerResponse(stored);
      }
    }

    const now = await getCurrentTime();

    if (isNewYearsEveBlackout(now)) {
      return generalValidationErrorResponse('Orders cannot be placed between 23:59 and 00:00 on December 31st');
    }

    const priced = await priceOrder({ sku, quantity, country, countryField, couponCode, now });
    if (!priced.ok) {
      return priced.response;
    }
    const { unitPrice, basePrice, discountRate, discountAmount, subtotalPrice, taxRate, taxAmount, totalPrice, appliedCouponCode } = priced;

    const orderNumber = `ORD-${crypto.randomUUID().toUpperCase()}`;
    const orderTimestamp = now;

    const responseBody = JSON.stringify({ orderNumber });

    return await persistOrder(
      scope,
      responseBody,
      appliedCouponCode,
      parsed.value.paymentToken ?? null,
      {
        orderNumber,
        orderTimestamp,
        country,
        sku,
        quantity,
        unitPrice,
        basePrice,
        discountRate,
        discountAmount,
        subtotalPrice,
        taxRate,
        taxAmount,
        totalPrice,
        appliedCouponCode,
        status: 'PLACED',
        owner: caller.subject,
        ownerName: caller.username,
        shippingAddress,
      },
    );
  } catch (error) {
    if (error instanceof ErpUnavailableError) {
      return erpUnavailableResponse(error);
    }
    if (error instanceof PaymentUnavailableError) {
      return paymentUnavailableResponse(error);
    }
    return internalErrorResponse(error);
  }
}

function blankAsUndefined(value: string | null): string | undefined {
  const trimmed = value?.trim();
  return trimmed === undefined || trimmed === '' ? undefined : trimmed;
}

export async function GET(request: NextRequest) {
  try {
    const caller = await resolveCaller(request);
    if (!caller) {
      return unauthorizedResponse('Authentication is required');
    }
    const params = request.nextUrl.searchParams;
    const pageResolution = resolvePage(params.get('page'), params.get('size'));
    if (!pageResolution.ok) {
      return validationErrorResponse(pageResolution.errors);
    }
    const pageSpec = pageResolution.value;
    // A customer always sees only their own orders; an admin may narrow to one customer's username.
    const filter: OrderFilter = {
      orderNumber: params.get('orderNumber') ?? undefined,
      owner: caller.admin ? null : caller.subject,
      ownerName: caller.admin ? blankAsUndefined(params.get('customer')) : undefined,
    };
    // Paged in the database: a COUNT over the same predicate, then one page of rows.
    const totalElements = await countOrders(filter);
    const orders = isPastEnd(pageSpec, totalElements)
      ? []
      : await findAllOrders(filter, { limit: pageSpec.size, offset: pageSpec.offset });

    return jsonResponseWithDecimals({
      orders: orders.map((o) => ({
        orderNumber: o.order_number,
        orderTimestamp: o.order_timestamp.toISOString(),
        country: o.country,
        sku: o.sku,
        quantity: o.quantity,
        totalPrice: new Decimal(o.total_price),
        appliedCouponCode: o.applied_coupon_code,
        status: o.status,
        customer: caller.admin ? o.owner_name : undefined,
      })),
      ...pageEnvelope(pageSpec, totalElements),
    });
  } catch (error) {
    return internalErrorResponse(error);
  }
}
