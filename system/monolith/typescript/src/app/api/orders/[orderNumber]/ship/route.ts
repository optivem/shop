import { type NextRequest, NextResponse } from 'next/server';
import { findByOrderNumber, markOrderShipped } from '@/lib/db';
import {
  carrierUnavailableResponse,
  conflictResponse,
  notFoundResponse,
  generalValidationErrorResponse,
  internalErrorResponse,
} from '@/lib/errors';
import { CarrierUnavailableError, createShipment } from '@/lib/external';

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

    const shipment = await createShipment(order.order_number);

    if (!(await markOrderShipped(order, shipment.trackingNumber))) {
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
