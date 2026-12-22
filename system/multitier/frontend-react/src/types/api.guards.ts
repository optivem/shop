// Runtime guards for API responses: a response is checked against its declared type
// instead of being cast, so a malformed body fails as an error result, not a TypeError while rendering.

import { OrderStatus, ShipmentStatus } from './api.types';
import type {
  BrowseCouponsItemResponse,
  BrowseCouponsResponse,
  BrowseCustomersResponse,
  BrowseOrderHistoryItemResponse,
  BrowseOrderHistoryResponse,
  PlaceOrderResponse,
  ProfileResponse,
  ShippingAddress,
  TrackOrderResponse,
  ViewOrderDetailsResponse,
} from './api.types';
import type { ProblemDetail, ValidationError } from './error.types';

export type Guard<T> = (value: unknown) => value is T;

type Shape<T> = { [K in keyof T]-?: (value: unknown) => boolean };

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function hasShape<T>(shape: Shape<T>): Guard<T> {
  const checks = Object.entries<(value: unknown) => boolean>(shape);
  return (value: unknown): value is T => isObject(value) && checks.every(([key, check]) => check(value[key]));
}

function isArrayOf<T>(guard: Guard<T>): Guard<T[]> {
  return (value: unknown): value is T[] => Array.isArray(value) && value.every(guard);
}

const isString = (value: unknown): value is string => typeof value === 'string';
const isNumber = (value: unknown): value is number => typeof value === 'number' && Number.isFinite(value);
// Money and rates arrive as decimal strings ("20.00", "0.2000"), never as JSON numbers.
const isDecimalString = (value: unknown): value is string => isString(value) && /^-?\d+(\.\d+)?$/.test(value);
const isStringOrNull = (value: unknown) => value === null || isString(value);
const isOptionalString = (value: unknown) => value == null || isString(value);
const isNumberOrNull = (value: unknown) => value === null || isNumber(value);
const isOptionalNumber = (value: unknown) => value == null || isNumber(value);
// Catalog prices are decimal strings too, but a plain JSON number is accepted so one backend's serializer can't blank the shop.
const isPrice = (value: unknown) => isDecimalString(value) || isNumber(value);
const isOrderStatus = (value: unknown): value is OrderStatus => Object.values<unknown>(OrderStatus).includes(value);

export const isPlaceOrderResponse = hasShape<PlaceOrderResponse>({ orderNumber: isString });

const isShippingAddress = hasShape<ShippingAddress>({
  firstName: isString,
  lastName: isString,
  street: isString,
  postalCode: isString,
  city: isString,
  country: isString,
});

export const isViewOrderDetailsResponse = hasShape<ViewOrderDetailsResponse>({
  orderNumber: isString,
  orderTimestamp: isString,
  country: isString,
  sku: isString,
  quantity: isNumber,
  unitPrice: isDecimalString,
  basePrice: isDecimalString,
  discountRate: isDecimalString,
  discountAmount: isDecimalString,
  subtotalPrice: isDecimalString,
  taxRate: isDecimalString,
  taxAmount: isDecimalString,
  totalPrice: isDecimalString,
  appliedCouponCode: isStringOrNull,
  status: isOrderStatus,
  shippingAddress: (value) => value == null || isShippingAddress(value),
  trackingNumber: isOptionalString,
});

const isShipmentStatus = (value: unknown) => Object.values<unknown>(ShipmentStatus).includes(value);

export const isTrackOrderResponse = hasShape<TrackOrderResponse>({
  trackingNumber: isString,
  status: isShipmentStatus,
});

export const isBrowseCustomersResponse: Guard<BrowseCustomersResponse> = isArrayOf(isString);

export const isBrowseOrderHistoryResponse = hasShape<BrowseOrderHistoryResponse>({
  orders: isArrayOf(
    hasShape<BrowseOrderHistoryItemResponse>({
      orderNumber: isString,
      orderTimestamp: isString,
      country: isString,
      sku: isString,
      quantity: isNumber,
      totalPrice: isDecimalString,
      appliedCouponCode: isStringOrNull,
      status: isOrderStatus,
      customer: isOptionalString,
    })
  ),
  totalPages: isOptionalNumber,
});

/** A product as the API sends it; product-service normalises the price to a string and the description to ''. */
export interface ProductPayload {
  sku: string;
  title: string;
  description?: string | null;
  brand: string;
  category: string;
  price: string | number;
  imageUrl?: string | null;
}

export const isProduct = hasShape<ProductPayload>({
  sku: isString,
  title: isString,
  description: isOptionalString,
  brand: isString,
  category: isString,
  price: isPrice,
  imageUrl: isOptionalString,
});

export const isProductList = isArrayOf(isProduct);

export const isProfileResponse = hasShape<ProfileResponse>({
  firstName: isOptionalString,
  lastName: isOptionalString,
  email: isOptionalString,
  street: isOptionalString,
  postalCode: isOptionalString,
  city: isOptionalString,
  country: isOptionalString,
});

export const isBrowseCouponsResponse = hasShape<BrowseCouponsResponse>({
  coupons: isArrayOf(
    hasShape<BrowseCouponsItemResponse>({
      code: isString,
      discountRate: isDecimalString,
      validFrom: isOptionalString,
      validTo: isOptionalString,
      usageLimit: isNumberOrNull,
      usedCount: isNumber,
      status: isString,
    })
  ),
});

const isValidationErrors = isArrayOf(hasShape<ValidationError>({ field: isString, message: isString }));

export const isProblemDetail = hasShape<ProblemDetail>({
  type: isOptionalString,
  title: isOptionalString,
  status: isNumber,
  detail: isOptionalString,
  errors: (value) => value == null || isValidationErrors(value),
  timestamp: isOptionalString,
});
