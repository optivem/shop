import type { Response } from 'supertest';
import { ComponentHarness } from '../support/component-harness';

/** Shipping and tracking an order through the real app and a real database, with the carrier stubbed. */
describe('Order Shipping (component)', () => {
  const harness = new ComponentHarness();

  beforeAll(async () => {
    await harness.start();
  }, 120_000);

  afterAll(async () => {
    await harness.stop();
  }, 60_000);

  beforeEach(async () => {
    await harness.resetState();
  });

  const placeOrder = async (): Promise<string> => {
    harness.returnsTime('2026-03-10T12:00:00Z');
    harness.returnsProduct('BOOK-123', 10.0);
    harness.returnsPromotion(false, 1.0);
    harness.returnsTaxRate('US', 0.1);

    const placed = await (
      await harness.customerApi()
    )
      .post('/api/orders')
      .send({ sku: 'BOOK-123', quantity: 2, country: 'US' });
    expect(placed.status).toBe(201);
    return (placed.body as { orderNumber: string }).orderNumber;
  };

  const expectProblem = (
    response: Response,
    status: number,
    detail: string,
  ) => {
    expect(response.status).toBe(status);
    expect(response.headers['content-type']).toContain(
      'application/problem+json',
    );
    expect(response.body).toMatchObject({ status, detail });
  };

  const ship = (orderNumber: string) =>
    harness.adminApi().post(`/api/orders/${orderNumber}/ship`);

  it('an admin ships an order, and its details show the tracking number', async () => {
    const orderNumber = await placeOrder();
    const customer = await harness.customerApi();
    const before = await customer.get(`/api/orders/${orderNumber}`);
    expect(before.body).toMatchObject({
      status: 'PLACED',
      trackingNumber: null,
    });
    harness.createsShipment('TRK-000001');
    harness.returnsShipment('TRK-000001', 'IN_TRANSIT');

    expect((await ship(orderNumber)).status).toBe(204);

    const after = await customer.get(`/api/orders/${orderNumber}`);
    expect(after.body).toMatchObject({
      status: 'SHIPPED',
      trackingNumber: 'TRK-000001',
    });
  });

  it('a customer cannot ship an order', async () => {
    const response = await (
      await harness.customerApi()
    ).post('/api/orders/ORD-1/ship');

    expect(response.status).toBe(403);
  });

  it('the order stays placed when the carrier is unavailable', async () => {
    const orderNumber = await placeOrder();
    harness.failsToCreateShipment();

    const response = await ship(orderNumber);

    expectProblem(response, 503, 'Shipping is temporarily unavailable');
    expect(response.headers['retry-after']).toBe('10');
    const order = await harness.orderRepo.findOneByOrFail({ orderNumber });
    expect(order).toMatchObject({ status: 'PLACED', trackingNumber: null });
  });

  it('a shipped order can be neither shipped again, cancelled nor delivered by hand', async () => {
    const orderNumber = await placeOrder();
    harness.createsShipment('TRK-000001');
    await ship(orderNumber);

    expectProblem(
      await ship(orderNumber),
      422,
      'Order cannot be shipped in its current status',
    );
    for (const action of ['cancel', 'deliver']) {
      const response = await harness
        .adminApi()
        .post(`/api/orders/${orderNumber}/${action}`);
      expect(response.status).toBe(422);
    }
  });

  it('shipping an order that does not exist is Not Found', async () => {
    expect((await ship('ORD-MISSING')).status).toBe(404);
  });

  const shippedOrder = async (): Promise<string> => {
    const orderNumber = await placeOrder();
    harness.createsShipment('TRK-000001');
    expect((await ship(orderNumber)).status).toBe(204);
    return orderNumber;
  };

  it('the owner tracks the shipment until the carrier reports the delivery', async () => {
    const orderNumber = await shippedOrder();
    const customer = await harness.customerApi();
    const track = () => customer.get(`/api/orders/${orderNumber}/tracking`);
    harness.returnsShipment('TRK-000001', 'IN_TRANSIT');

    const inTransit = await track();
    expect(inTransit.status).toBe(200);
    expect(inTransit.body).toEqual({
      trackingNumber: 'TRK-000001',
      status: 'IN_TRANSIT',
    });

    harness.returnsShipment('TRK-000001', 'DELIVERED');
    expect((await track()).body).toMatchObject({ status: 'DELIVERED' });
    const order = await harness.orderRepo.findOneByOrFail({ orderNumber });
    expect(order.status).toBe('DELIVERED');
  });

  it('two views of a delivered shipment at once both show it, and it is recorded once', async () => {
    const orderNumber = await shippedOrder();
    const shipped = await harness.orderRepo.findOneByOrFail({ orderNumber });
    harness.returnsShipment('TRK-000001', 'DELIVERED');

    const views = await Promise.all(
      [1, 2].map(() => harness.adminApi().get(`/api/orders/${orderNumber}`)),
    );

    for (const view of views) {
      expect(view.status).toBe(200);
      expect(view.body).toMatchObject({ status: 'DELIVERED' });
    }
    const delivered = await harness.orderRepo.findOneByOrFail({ orderNumber });
    expect(delivered.status).toBe('DELIVERED');
    expect(Number(delivered.version)).toBe(Number(shipped.version) + 1);
  });

  it('without the carrier the details still show, and tracking is unavailable', async () => {
    const orderNumber = await shippedOrder();
    harness.returnsNoShipment('TRK-000001');

    const details = await harness.adminApi().get(`/api/orders/${orderNumber}`);
    expect(details.status).toBe(200);
    expect(details.body).toMatchObject({
      status: 'SHIPPED',
      trackingNumber: 'TRK-000001',
    });
    expectProblem(
      await harness.adminApi().get(`/api/orders/${orderNumber}/tracking`),
      503,
      'Tracking is temporarily unavailable',
    );
  });

  it('an order that is not shipped has nothing to track, and is hidden from other customers', async () => {
    const orderNumber = await placeOrder();
    const path = `/api/orders/${orderNumber}/tracking`;

    expectProblem(
      await harness.adminApi().get(path),
      422,
      'Order has no shipment to track',
    );
    const other = await harness.customerApi('customer-b');
    expect((await other.get(path)).status).toBe(404);
  });
});
