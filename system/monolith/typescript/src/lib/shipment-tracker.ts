import { markOrderDelivered, type OrderRow } from './db';
import { CarrierUnavailableError, getShipment, type CarrierShipmentStatus } from './external';
import { logger } from './logger';
import type { OrderStatus } from './order-status';

type ShippedOrder = Pick<OrderRow, 'order_number' | 'status' | 'tracking_number'>;

/** Where an order's shipment is: the carrier's tracking number and the shipment status. */
export interface OrderTracking {
  trackingNumber: string;
  status: CarrierShipmentStatus;
}

/**
 * Where the order's shipment is (UC-015). Null when there is none: the order was never shipped, or an admin
 * marked it delivered by hand. The carrier not answering is a CarrierUnavailableError.
 */
export async function trackShipment(order: ShippedOrder): Promise<OrderTracking | null> {
  const trackingNumber = order.tracking_number;
  if (!trackingNumber || (order.status !== 'SHIPPED' && order.status !== 'DELIVERED')) {
    return null;
  }
  const status = order.status === 'DELIVERED' ? 'DELIVERED' : await pollCarrier(order.order_number, trackingNumber);
  return { trackingNumber, status };
}

/**
 * The status to show with the order's details. The order itself is known without the carrier, so when the
 * carrier does not answer the details still show, with the status as stored.
 */
export async function currentOrderStatus(order: ShippedOrder): Promise<OrderStatus> {
  if (order.status !== 'SHIPPED') {
    return order.status;
  }
  try {
    return (await trackShipment(order))?.status === 'DELIVERED' ? 'DELIVERED' : 'SHIPPED';
  } catch (error) {
    if (!(error instanceof CarrierUnavailableError)) {
      throw error;
    }
    logger.warn(`Order ${order.order_number}: the carrier is unavailable, showing the stored status`, error);
    return order.status;
  }
}

/** Asks the carrier where the shipment is, and moves the order to DELIVERED once it reports the delivery. */
async function pollCarrier(orderNumber: string, trackingNumber: string): Promise<CarrierShipmentStatus> {
  const { status } = await getShipment(trackingNumber);
  if (status === 'DELIVERED') {
    await markOrderDelivered(orderNumber);
  }
  return status;
}
