import { type NextRequest, NextResponse } from 'next/server';
import { findAccessibleOrder } from '@/lib/db';
import { resolveCaller } from '@/lib/auth/caller';
import {
  carrierUnavailableResponse,
  generalValidationErrorResponse,
  internalErrorResponse,
  notFoundResponse,
  unauthorizedResponse,
} from '@/lib/errors';
import { CarrierUnavailableError } from '@/lib/external';
import { trackShipment } from '@/lib/shipment-tracker';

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

    const tracking = await trackShipment(order);
    if (!tracking) {
      return generalValidationErrorResponse('Order has no shipment to track');
    }

    return NextResponse.json(tracking);
  } catch (error) {
    if (error instanceof CarrierUnavailableError) {
      return carrierUnavailableResponse(error);
    }
    return internalErrorResponse(error);
  }
}
