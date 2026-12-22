import type { NextRequest } from 'next/server';
import { GET as viewOrder } from '@/app/api/orders/[orderNumber]/route';
import { GET as trackOrder } from '@/app/api/orders/[orderNumber]/tracking/route';
import { resolveCaller } from '@/lib/auth/caller';
import { findAccessibleOrder, markOrderDelivered, type OrderRow } from '@/lib/db';
import { resetExternalCallPolicies } from '@/lib/resilience';

jest.mock('@/lib/db', () => ({ findAccessibleOrder: jest.fn(), markOrderDelivered: jest.fn() }));
jest.mock('@/lib/auth/caller', () => ({ resolveCaller: jest.fn() }));

const ORDER_NUMBER = 'ORD-1';
const TRACKING_NUMBER = 'TRK-000001';
const OWNER = {
  subject: 'sub-a',
  username: 'customer-a',
  admin: false,
  email: null,
  firstName: null,
  lastName: null,
  country: null,
};

function givenOrder(status: OrderRow['status'], trackingNumber: string | null): void {
  jest.mocked(findAccessibleOrder).mockResolvedValue({
    order_number: ORDER_NUMBER,
    order_timestamp: new Date('2026-01-01T00:00:00Z'),
    country: 'US',
    sku: 'BOOK-123',
    quantity: 1,
    unit_price: '10.00',
    base_price: '10.00',
    discount_rate: '0.0000',
    discount_amount: '0.00',
    subtotal_price: '10.00',
    tax_rate: '0.1000',
    tax_amount: '1.00',
    total_price: '11.00',
    status,
    tracking_number: trackingNumber,
  } as OrderRow);
}

function carrierAnswers(status: number, body: unknown = {}) {
  return jest
    .spyOn(global, 'fetch')
    .mockImplementation(() => Promise.resolve(new Response(JSON.stringify(body), { status })));
}

const context = () => ({ params: Promise.resolve({ orderNumber: ORDER_NUMBER }) });
const view = () => viewOrder({} as NextRequest, context());
const track = () => trackOrder({} as NextRequest, context());

async function expectProblem(response: Response, status: number, detail: string): Promise<void> {
  expect(response.status).toBe(status);
  expect(response.headers.get('content-type')).toBe('application/problem+json');
  expect(await response.json()).toMatchObject({ status, detail });
}

beforeEach(() => {
  jest.mocked(resolveCaller).mockResolvedValue(OWNER);
  jest.mocked(findAccessibleOrder).mockReset();
  jest.mocked(markOrderDelivered).mockReset().mockResolvedValue(undefined);
});

afterEach(() => {
  jest.restoreAllMocks();
  resetExternalCallPolicies();
});

describe('GET /api/orders/{orderNumber}', () => {
  it('shows a shipped order that is in transit as shipped, with its tracking number', async () => {
    givenOrder('SHIPPED', TRACKING_NUMBER);
    carrierAnswers(200, { trackingNumber: TRACKING_NUMBER, status: 'IN_TRANSIT' });

    expect(await (await view()).json()).toMatchObject({ status: 'SHIPPED', trackingNumber: TRACKING_NUMBER });
    expect(markOrderDelivered).not.toHaveBeenCalled();
  });

  it('moves the order to delivered once the carrier reports the delivery', async () => {
    givenOrder('SHIPPED', TRACKING_NUMBER);
    carrierAnswers(200, { trackingNumber: TRACKING_NUMBER, status: 'DELIVERED' });

    expect(await (await view()).json()).toMatchObject({ status: 'DELIVERED', trackingNumber: TRACKING_NUMBER });
    expect(markOrderDelivered).toHaveBeenCalledWith(ORDER_NUMBER);
  });

  it('shows the stored status when the carrier is unavailable', async () => {
    givenOrder('SHIPPED', TRACKING_NUMBER);
    carrierAnswers(404);

    const response = await view();

    expect(response.status).toBe(200);
    expect(await response.json()).toMatchObject({ status: 'SHIPPED', trackingNumber: TRACKING_NUMBER });
  });

  it.each(['PLACED', 'CANCELLED', 'DELIVERED'] as const)('does not ask the carrier about an order that is %s', async (status) => {
    givenOrder(status, null);
    const carrier = carrierAnswers(200, { status: 'DELIVERED' });

    expect(await (await view()).json()).toMatchObject({ status, trackingNumber: null });
    expect(carrier).not.toHaveBeenCalled();
  });
});

describe('GET /api/orders/{orderNumber}/tracking', () => {
  it('tells where the shipment is', async () => {
    givenOrder('SHIPPED', TRACKING_NUMBER);
    carrierAnswers(200, { trackingNumber: TRACKING_NUMBER, status: 'IN_TRANSIT' });

    const response = await track();

    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ trackingNumber: TRACKING_NUMBER, status: 'IN_TRANSIT' });
    expect(findAccessibleOrder).toHaveBeenCalledWith(ORDER_NUMBER, OWNER);
  });

  it('moves the order to delivered once the carrier reports the delivery', async () => {
    givenOrder('SHIPPED', TRACKING_NUMBER);
    carrierAnswers(200, { trackingNumber: TRACKING_NUMBER, status: 'DELIVERED' });

    expect(await (await track()).json()).toEqual({ trackingNumber: TRACKING_NUMBER, status: 'DELIVERED' });
    expect(markOrderDelivered).toHaveBeenCalledWith(ORDER_NUMBER);
  });

  it('knows a delivered shipment without asking the carrier', async () => {
    givenOrder('DELIVERED', TRACKING_NUMBER);
    const carrier = carrierAnswers(503);

    expect(await (await track()).json()).toEqual({ trackingNumber: TRACKING_NUMBER, status: 'DELIVERED' });
    expect(carrier).not.toHaveBeenCalled();
  });

  it.each(['PLACED', 'CANCELLED', 'DELIVERED'] as const)('refuses an order that is %s without a shipment', async (status) => {
    givenOrder(status, null);
    await expectProblem(await track(), 422, 'Order has no shipment to track');
  });

  it('reports an unavailable carrier', async () => {
    givenOrder('SHIPPED', TRACKING_NUMBER);
    carrierAnswers(404);
    await expectProblem(await track(), 503, 'Tracking is temporarily unavailable');
  });

  it('reports an order the caller may not see as missing', async () => {
    jest.mocked(findAccessibleOrder).mockResolvedValue(null);
    await expectProblem(await track(), 404, 'Order ORD-1 does not exist.');
  });

  it('needs a signed-in caller', async () => {
    jest.mocked(resolveCaller).mockResolvedValue(null);
    expect((await track()).status).toBe(401);
  });
});
