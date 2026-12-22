import type { NextRequest } from 'next/server';
import { POST } from '@/app/api/orders/[orderNumber]/ship/route';
import { findByOrderNumber, markOrderShipped, type OrderRow } from '@/lib/db';
import { resetExternalCallPolicies } from '@/lib/resilience';

jest.mock('@/lib/db', () => ({ findByOrderNumber: jest.fn(), markOrderShipped: jest.fn() }));

const ORDER_NUMBER = 'ORD-1';

function givenOrder(status: OrderRow['status']): void {
  jest.mocked(findByOrderNumber).mockResolvedValue({ order_number: ORDER_NUMBER, status, version: '3' } as OrderRow);
}

function carrierAnswers(status: number, body: unknown = {}) {
  return jest
    .spyOn(global, 'fetch')
    .mockImplementation(() => Promise.resolve(new Response(JSON.stringify(body), { status })));
}

const ship = () => POST({} as NextRequest, { params: Promise.resolve({ orderNumber: ORDER_NUMBER }) });

async function detailOf(response: Response): Promise<unknown> {
  return ((await response.json()) as { detail: unknown }).detail;
}

beforeEach(() => {
  jest.mocked(findByOrderNumber).mockReset();
  jest.mocked(markOrderShipped).mockReset().mockResolvedValue(true);
});

afterEach(() => {
  jest.restoreAllMocks();
  resetExternalCallPolicies();
});

describe('POST /api/orders/{orderNumber}/ship', () => {
  it('ships a placed order and stores its tracking number', async () => {
    givenOrder('PLACED');
    carrierAnswers(201, { trackingNumber: 'TRK-000001', orderNumber: ORDER_NUMBER, status: 'IN_TRANSIT' });

    expect((await ship()).status).toBe(204);

    expect(markOrderShipped).toHaveBeenCalledWith(expect.objectContaining({ version: '3' }), 'TRK-000001');
  });

  it.each(['SHIPPED', 'CANCELLED', 'DELIVERED'] as const)(
    'refuses an order that is %s without asking the carrier',
    async (status) => {
      givenOrder(status);
      const carrier = carrierAnswers(201, { trackingNumber: 'TRK-000002' });

      const response = await ship();

      expect(response.status).toBe(422);
      expect(await detailOf(response)).toBe('Order cannot be shipped in its current status');
      expect(carrier).not.toHaveBeenCalled();
      expect(markOrderShipped).not.toHaveBeenCalled();
    }
  );

  it('leaves the order placed when the carrier is unavailable', async () => {
    givenOrder('PLACED');
    carrierAnswers(503);

    const response = await ship();

    expect(response.status).toBe(503);
    expect(response.headers.get('content-type')).toBe('application/problem+json');
    expect(response.headers.get('retry-after')).toBe('10');
    expect(await detailOf(response)).toBe('Shipping is temporarily unavailable');
    expect(markOrderShipped).not.toHaveBeenCalled();
  });

  it('reports a conflict when the order changed during the carrier call', async () => {
    givenOrder('PLACED');
    carrierAnswers(201, { trackingNumber: 'TRK-000001' });
    jest.mocked(markOrderShipped).mockResolvedValue(false);

    expect((await ship()).status).toBe(409);
  });

  it('reports an order that does not exist', async () => {
    jest.mocked(findByOrderNumber).mockResolvedValue(null);

    const response = await ship();

    expect(response.status).toBe(404);
    expect(await detailOf(response)).toBe('Order ORD-1 does not exist.');
  });
});
