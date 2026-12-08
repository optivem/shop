import { expect } from '@playwright/test';
import { withCarrier } from '../../../../src/testkit/fixtures/withCarrier.js';
import type { ExternalSystemMode } from '../../../../src/testkit/dsl/port/external-system-mode.js';

// What the Carrier promises: it creates a shipment with a tracking number and reports the shipment's status,
// in transit until it is delivered. The simulator numbers its shipments itself; the stub is told the numbers and statuses.
const STAGED_TRACKING_NUMBER = 'TRK-000123';

// Reads the tracking number of a created shipment; a failed creation yields '' and the test's own success assertion reports it.
function trackingNumberOf(created: { success: boolean; value?: { trackingNumber: string } }): string {
  return created.success ? (created.value?.trackingNumber ?? '') : '';
}

export function registerCarrierContractTests(externalSystemMode: ExternalSystemMode): void {
  const test = withCarrier(externalSystemMode);

  test('shouldBeAbleToGoToCarrier', async ({ carrier }) => {
    const result = await carrier.goToCarrier();

    expect(result.success).toBe(true);
  });

  test('shouldCreateShipmentWithTrackingNumber', async ({ carrier }) => {
    await carrier.returnsShipmentCreated(STAGED_TRACKING_NUMBER);

    const result = await carrier.createShipment({ orderNumber: 'ORD-1001' });

    expect(result).toMatchObject({ success: true, value: { status: 'IN_TRANSIT' } });
    expect(result.success && result.value.trackingNumber).toBeTruthy();
  });

  test('shouldReturnTrackingOfShipmentInTransit', async ({ carrier }) => {
    await carrier.returnsShipmentCreated(STAGED_TRACKING_NUMBER);
    const created = await carrier.createShipment({ orderNumber: 'ORD-1001' });
    const trackingNumber = trackingNumberOf(created);
    await carrier.returnsShipmentStatus(trackingNumber, 'IN_TRANSIT');

    const result = await carrier.getShipment(trackingNumber);

    expect(created.success).toBe(true);
    expect(result).toMatchObject({ success: true, value: { trackingNumber, status: 'IN_TRANSIT' } });
  });

  test('shouldReturnTrackingOfDeliveredShipment', async ({ carrier }) => {
    await carrier.returnsShipmentCreated(STAGED_TRACKING_NUMBER);
    const created = await carrier.createShipment({ orderNumber: 'ORD-1001' });
    const trackingNumber = trackingNumberOf(created);
    await carrier.returnsShipmentStatus(trackingNumber, 'DELIVERED');

    const result = await carrier.getShipment(trackingNumber);

    expect(created.success).toBe(true);
    expect(result).toMatchObject({ success: true, value: { status: 'DELIVERED' } });
  });
}
