import { z } from 'zod';
import { CARRIER_SHIPMENT_STATUSES, ORDER_STATUSES } from './order-status';

// Response shapes of the monolith's own API, as read by the pages. Responses are parsed, not cast,
// so a malformed body fails with a clear message instead of a TypeError while rendering.

const fieldErrorSchema = z.object({
  field: z.string().nullish(),
  message: z.string(),
});

const errorDataSchema = z.object({
  detail: z.string().nullish(),
  errors: z.array(fieldErrorSchema).nullish(),
});

export const orderDetailSchema = z.object({
  orderNumber: z.string(),
  orderTimestamp: z.string(),
  country: z.string(),
  sku: z.string(),
  quantity: z.number(),
  unitPrice: z.string(),
  basePrice: z.string(),
  discountRate: z.string(),
  discountAmount: z.string(),
  subtotalPrice: z.string(),
  taxRate: z.string(),
  taxAmount: z.string(),
  totalPrice: z.string(),
  appliedCouponCode: z.string().nullable(),
  status: z.enum(ORDER_STATUSES),
  // Absent for Quick orders and older orders.
  shippingAddress: z
    .object({
      firstName: z.string(),
      lastName: z.string(),
      street: z.string(),
      postalCode: z.string(),
      city: z.string(),
      country: z.string(),
    })
    .nullish(),
  // Null for free orders and orders placed before payments were taken.
  paymentReference: z.string().nullish(),
  // Null until the order is shipped.
  trackingNumber: z.string().nullish(),
});

export const trackOrderResponseSchema = z.object({
  trackingNumber: z.string(),
  status: z.enum(CARRIER_SHIPMENT_STATUSES),
});

export const ordersResponseSchema = z.object({
  orders: z.array(
    z.object({
      orderNumber: z.string(),
      orderTimestamp: z.string(),
      sku: z.string(),
      quantity: z.number(),
      country: z.string(),
      totalPrice: z.string(),
      appliedCouponCode: z.string().nullish(),
      status: z.enum(ORDER_STATUSES),
      customer: z.string().nullish(),
    })
  ),
  totalPages: z.number().nullish(),
});

export const couponsResponseSchema = z.object({
  coupons: z.array(
    z.object({
      code: z.string(),
      discountRate: z.string(),
      validFrom: z.string().nullish(),
      validTo: z.string().nullish(),
      usageLimit: z.number().nullish(),
      usedCount: z.number(),
      status: z.string().nullish(),
    })
  ),
});

export const placeOrderResponseSchema = z.object({ orderNumber: z.string() });

export const productSchema = z.object({
  sku: z.string(),
  title: z.string().nullish(),
  description: z.string().nullish(),
  brand: z.string().nullish(),
  category: z.string().nullish(),
  price: z.string(),
  imageUrl: z.string().nullish(),
});

export const productsResponseSchema = z.array(productSchema);

// The usernames that have placed an order, A to Z: a bare JSON array.
export const customersResponseSchema = z.array(z.string());

export const profileResponseSchema = z.object({
  firstName: z.string().nullish(),
  lastName: z.string().nullish(),
  email: z.string().nullish(),
  street: z.string().nullish(),
  postalCode: z.string().nullish(),
  city: z.string().nullish(),
  country: z.string().nullish(),
});

export type ErrorData = z.infer<typeof errorDataSchema>;
export type OrderDetail = z.infer<typeof orderDetailSchema>;
export type Order = z.infer<typeof ordersResponseSchema>['orders'][number];
export type Coupon = z.infer<typeof couponsResponseSchema>['coupons'][number];
export type TrackOrderResponse = z.infer<typeof trackOrderResponseSchema>;
export type ApiProduct = z.infer<typeof productSchema>;
export type ProfileResponseData = z.infer<typeof profileResponseSchema>;

export async function parseJson<T>(response: Response, schema: z.ZodType<T>): Promise<T> {
  const body: unknown = await response.json();
  const result = schema.safeParse(body);
  if (!result.success) {
    throw new Error(`Unexpected response from server: ${z.prettifyError(result.error)}`, { cause: result.error });
  }
  return result.data;
}

// An error body that is not JSON or not the expected shape yields no detail, so callers fall back to their default message.
export async function readErrorData(response: Response): Promise<ErrorData> {
  const body: unknown = await response.json().catch(() => undefined);
  const result = errorDataSchema.safeParse(body);
  return result.success ? result.data : {};
}

export function formatFieldErrors(data: ErrorData): string[] {
  return (data.errors ?? []).map((err) => (err.field ? `${err.field}: ${err.message}` : err.message));
}
