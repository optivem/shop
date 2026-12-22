import type { NextRequest } from 'next/server';
import Decimal from 'decimal.js';
import { findAccessibleOrder } from '@/lib/db';
import { resolveCaller } from '@/lib/auth/caller';
import { notFoundResponse, internalErrorResponse, unauthorizedResponse } from '@/lib/errors';
import { jsonResponseWithDecimals } from '@/lib/decimal-format';
import { currentOrderStatus } from '@/lib/shipment-tracker';

export async function GET(
  request: NextRequest,
  { params }: { params: Promise<{ orderNumber: string }> }
) {
  try {
    const caller = await resolveCaller(request);
    if (!caller) {
      return unauthorizedResponse('Authentication is required');
    }
    const { orderNumber } = await params;
    const order = await findAccessibleOrder(orderNumber, caller);

    if (!order) {
      return notFoundResponse(`Order ${orderNumber} does not exist.`);
    }

    const status = await currentOrderStatus(order);

    return jsonResponseWithDecimals({
      orderNumber: order.order_number,
      orderTimestamp: order.order_timestamp.toISOString(),
      country: order.country,
      sku: order.sku,
      quantity: order.quantity,
      unitPrice: new Decimal(order.unit_price),
      basePrice: new Decimal(order.base_price),
      discountRate: new Decimal(order.discount_rate),
      discountAmount: new Decimal(order.discount_amount),
      subtotalPrice: new Decimal(order.subtotal_price),
      taxRate: new Decimal(order.tax_rate),
      taxAmount: new Decimal(order.tax_amount),
      totalPrice: new Decimal(order.total_price),
      appliedCouponCode: order.applied_coupon_code,
      status,
      shippingAddress: order.shipping_address ?? null,
      paymentReference: order.payment_reference ?? null,
      trackingNumber: order.tracking_number ?? null,
    });
  } catch (error) {
    return internalErrorResponse(error);
  }
}
