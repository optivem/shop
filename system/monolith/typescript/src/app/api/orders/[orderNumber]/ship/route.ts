import { type NextRequest, NextResponse } from 'next/server';
import { findByOrderNumber, markOrderShipped } from '@/lib/db';
import {
  carrierUnavailableResponse,
  conflictResponse,
  notFoundResponse,
  generalValidationErrorResponse,
  internalErrorResponse,
} from '@/lib/errors';
import { logger } from '@/lib/logger';
import { CarrierUnavailableError, cancelShipment, createShipment } from '@/lib/external';

/**
 * Hands a placed order to the carrier and keeps the shipment's tracking number (UC-012). The carrier is asked
 * before the order changes, so when it cannot answer the order stays PLACED and the admin can try again.
 */
export async function POST(
  _request: NextRequest,
  { params }: { params: Promise<{ orderNumber: string }> }
) {
  try {
    const { orderNumber } = await params;

    const order = await findByOrderNumber(orderNumber);

    if (!order) {
      return notFoundResponse(`Order ${orderNumber} does not exist.`);
    }

    if (order.status !== 'PLACED') {
      return generalValidationErrorResponse('Order cannot be shipped in its current status');
    }

    const { trackingNumber } = await createShipment(order.order_number);

    let saved: boolean;
    try {
      saved = await saveShipment(orderNumber, trackingNumber);
    } catch (error) {
      await cancelUnsavedShipment(orderNumber, trackingNumber);
      throw error;
    }
    if (!saved) {
      await cancelUnsavedShipment(orderNumber, trackingNumber);
      return conflictResponse();
    }

    return new NextResponse(null, { status: 204 });
  } catch (error) {
    if (error instanceof CarrierUnavailableError) {
      return carrierUnavailableResponse(error);
    }
    return internalErrorResponse(error);
  }
}

// The order is read again after the carrier answered, and saved only if it is still PLACED. The update checks the
// version that was just read, so a ship or cancel running at the same time cannot be overwritten.
async function saveShipment(orderNumber: string, trackingNumber: string): Promise<boolean> {
  const order = await findByOrderNumber(orderNumber);
  return order?.status === 'PLACED' && markOrderShipped(order, trackingNumber);
}

// Cancels a shipment no shipped order refers to. A second request to ship the same order gets the same shipment
// from the carrier, so one the order already holds is left alone. Never throws: the caller reports what went wrong.
async function cancelUnsavedShipment(orderNumber: string, trackingNumber: string): Promise<void> {
  try {
    if ((await storedTrackingNumber(orderNumber)) !== trackingNumber) {
      await cancelShipment(trackingNumber);
    }
  } catch (error) {
    logger.error(`Failed to cancel shipment ${trackingNumber} of order ${orderNumber} at the carrier`, error);
  }
}

// An order that cannot be read either is treated as not holding the shipment, so the shipment is still cancelled.
async function storedTrackingNumber(orderNumber: string): Promise<string | null | undefined> {
  try {
    return (await findByOrderNumber(orderNumber))?.tracking_number;
  } catch (error) {
    logger.warn(`Order ${orderNumber} could not be read before cancelling its shipment`, error);
    return undefined;
  }
}
