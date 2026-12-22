import { type NextRequest, NextResponse } from 'next/server';
import { findByOrderNumber, markOrderShipped, withLockedOrder } from '@/lib/db';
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

    // The save checks the version read before the carrier was asked: an order that changed since keeps that change.
    let saved: boolean;
    try {
      saved = await markOrderShipped(order, trackingNumber);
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

// Cancels a shipment no shipped order refers to. A second request to ship the same order gets the same shipment
// from the carrier, so under the order's row lock: one the order already holds is left alone; otherwise the version
// moves on, so a request still in flight with this shipment cannot save it. When the order cannot be locked or read,
// nothing is cancelled: the next ship gets the same shipment back. Never throws: the caller reports what went wrong.
async function cancelUnsavedShipment(orderNumber: string, trackingNumber: string): Promise<void> {
  try {
    await withLockedOrder(orderNumber, async (order) => {
      if (order.trackingNumber === trackingNumber) {
        return;
      }
      await order.bumpVersion();
      try {
        await cancelShipment(trackingNumber);
      } catch (error) {
        logger.error(`Failed to cancel shipment ${trackingNumber} of order ${orderNumber} at the carrier`, error);
      }
    });
  } catch (error) {
    logger.error(`Could not update order ${orderNumber} while releasing shipment ${trackingNumber}`, error);
  }
}
