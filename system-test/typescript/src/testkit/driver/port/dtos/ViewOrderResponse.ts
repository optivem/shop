import type { ShippingAddress } from './ShippingAddress.js';

export interface ViewOrderResponse {
  orderNumber: string;
  orderTimestamp: string;
  sku: string;
  quantity: number;
  unitPrice: string;
  basePrice?: string;
  discountRate?: string;
  discountAmount?: string;
  subtotalPrice?: string;
  taxRate?: string;
  taxAmount?: string;
  totalPrice: string;
  country?: string;
  appliedCouponCode?: string | null;
  /** The Payment provider's reference for the order's payment; null for a free order. API only: unset on the UI. */
  paymentReference?: string | null;
  /** The carrier's tracking number; null until the order is shipped. */
  trackingNumber?: string | null;
  status: string;
  /** Null for an order placed without an address (Quick order); not read by the UI channel. */
  shippingAddress?: ShippingAddress | null;
  /** UI only: whether the order details offer Cancel Order; unset on the API. */
  cancelOffered?: boolean | null;
  /** UI only: whether the order details offer Deliver Order; unset on the API. */
  deliverOffered?: boolean | null;
  /** UI only: whether the order details offer Ship Order; unset on the API. */
  shipOffered?: boolean | null;
}
