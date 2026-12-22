import { expect } from '@playwright/test';
import { withCarrier } from '../../../../src/testkit/fixtures/withCarrier.js';
import { registerCarrierContractTests } from './BaseCarrierContractTest.js';

const test = withCarrier('stub');

// Isolated: the stub's one create-shipment endpoint answers one tracking number at a time, so no other test may stage it meanwhile.
test.describe('@isolated', () => {
  test.describe.configure({ mode: 'serial' });
  registerCarrierContractTests('stub');

  // Scenarios run in parallel against one stub, so what one stages must not change another's answers.
  test('shouldKeepEachOrdersShipmentApart', async ({ carrier, otherCarrier }) => {
    await carrier.returnsShipmentCreatedFor('ORD-2001', 'TRK-002001');
    await otherCarrier.returnsShipmentCreatedFor('ORD-2002', 'TRK-002002');
    await carrier.returnsShipmentStatus('TRK-002001', 'DELIVERED');

    const created = await carrier.createShipment({ orderNumber: 'ORD-2001' });
    const otherCreated = await carrier.createShipment({ orderNumber: 'ORD-2002' });
    const delivered = await carrier.getShipment('TRK-002001');
    const other = await carrier.getShipment('TRK-002002');

    expect(created).toMatchObject({ success: true, value: { trackingNumber: 'TRK-002001' } });
    expect(otherCreated).toMatchObject({ success: true, value: { trackingNumber: 'TRK-002002' } });
    expect(delivered).toMatchObject({ success: true, value: { status: 'DELIVERED', orderNumber: 'ORD-2001' } });
    expect(other).toMatchObject({ success: true, value: { status: 'IN_TRANSIT', orderNumber: 'ORD-2002' } });
  });
});
