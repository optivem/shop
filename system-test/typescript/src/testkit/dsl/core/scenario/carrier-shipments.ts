import { expect } from '@playwright/test';
import { type Result, failure } from '../../../common/result.js';
import type { SystemError } from '../../../driver/port/dtos/errors/SystemError.js';
import type { ViewOrderResponse } from '../../../driver/port/dtos/ViewOrderResponse.js';
import type { UseCaseContext } from '../shared/use-case-context.js';
import type { AppContext } from './app-context.js';
import { DEFAULTS } from './defaults.js';

/** The carrier gives this order's shipment a tracking number of the scenario's own; the real carrier numbers it itself. */
export async function stageShipment(app: AppContext, useCaseContext: UseCaseContext, orderNumber: string): Promise<void> {
  const trackingNumber = useCaseContext.getParamValue(`${DEFAULTS.TRACKING_NUMBER}-${orderNumber}`);
  const staged = await app.carrier().returnsShipmentCreatedFor(orderNumber, trackingNumber);
  if (!staged.success) {
    throw new Error(`Failed to stage the shipment of order ${orderNumber}: ${staged.error.message}`);
  }
}

/** Creating a shipment fails as the carrier being unavailable. */
export async function stageCarrierUnavailable(app: AppContext): Promise<void> {
  const staged = await app.carrier().returnsUnavailable();
  if (!staged.success) {
    throw new Error(`Failed to stage the carrier as unavailable: ${staged.error.message}`);
  }
}

/** The carrier delivers the order's shipment and says so when it is next asked. */
export async function reportDelivery(app: AppContext, orderNumber: string): Promise<Result<void, SystemError>> {
  // The admin's view: it can read any customer's order, with its tracking number.
  const viewed = await app.actingAs(await app.scenarioAdmin(), () => app.myShop('static').viewOrder({ orderNumber }));
  if (!viewed.success) {
    throw new Error(`Order ${orderNumber} could not be viewed for its tracking number: ${JSON.stringify(viewed.error)}`);
  }
  if (!viewed.value.trackingNumber) {
    throw new Error(`Only a shipped order, with a tracking number, can be reported delivered; order ${orderNumber} has none`);
  }

  const reported = await app.carrier().returnsShipmentStatus(viewed.value.trackingNumber, 'DELIVERED');
  return reported.success ? reported : failure({ message: reported.error.message, fieldErrors: [] });
}

/** The order shows the tracking number of a shipment the carrier made for this very order. */
export async function expectTrackingNumberFromCarrier(app: AppContext, order: ViewOrderResponse): Promise<void> {
  expect(order.trackingNumber, 'Tracking number').toBeTruthy();
  const shipment = await app.carrier().getShipment(order.trackingNumber ?? '');
  expect(shipment, `The carrier's shipment ${order.trackingNumber} of order ${order.orderNumber}`).toMatchObject({
    success: true,
    value: { trackingNumber: order.trackingNumber, orderNumber: order.orderNumber },
  });
}
