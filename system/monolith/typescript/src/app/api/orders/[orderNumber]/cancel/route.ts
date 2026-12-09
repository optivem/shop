import { type NextRequest, NextResponse } from 'next/server';
import { findAccessibleOrder, updateOrderStatus } from '@/lib/db';
import { resolveCaller } from '@/lib/auth/caller';
import { getCurrentTime } from '@/lib/external';
import {
  conflictResponse,
  notFoundResponse,
  generalValidationErrorResponse,
  internalErrorResponse,
  unauthorizedResponse,
} from '@/lib/errors';

export async function POST(
  request: NextRequest,
  { params }: { params: Promise<{ orderNumber: string }> }
) {
  try {
    const caller = await resolveCaller(request);
    if (!caller) {
      return unauthorizedResponse('Authentication is required');
    }
    const { orderNumber } = await params;

    const now = await getCurrentTime();
    const utcMonth = now.getUTCMonth();
    const utcDay = now.getUTCDate();

    if (utcMonth === 11 && utcDay === 31) {
      const blackoutStart = new Date(Date.UTC(now.getUTCFullYear(), 11, 31, 22, 0, 0));
      const blackoutEnd = new Date(Date.UTC(now.getUTCFullYear(), 11, 31, 22, 30, 0));

      if (now >= blackoutStart && now <= blackoutEnd) {
        return generalValidationErrorResponse(
          'Order cancellation is not allowed on December 31st between 22:00 and 22:30'
        );
      }
    }

    const order = await findAccessibleOrder(orderNumber, caller);

    if (!order) {
      return notFoundResponse(`Order ${orderNumber} does not exist.`);
    }

    if (order.status === 'CANCELLED') {
      return generalValidationErrorResponse('Order has already been cancelled');
    }

    if (order.status !== 'PLACED') {
      return generalValidationErrorResponse('Order cannot be cancelled in its current status');
    }

    if (!(await updateOrderStatus(order, 'CANCELLED'))) {
      return conflictResponse();
    }

    return new NextResponse(null, { status: 204 });
  } catch (error) {
    return internalErrorResponse(error);
  }
}
