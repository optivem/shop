import type { NextRequest } from 'next/server';
import { POST } from '@/app/api/orders/[orderNumber]/ship/route';
import { findByOrderNumber, markOrderShipped, type OrderRow } from '@/lib/db';
import { logger } from '@/lib/logger';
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

function orderThen(later: Partial<OrderRow>): void {
  givenOrder('PLACED');
  const placed = { order_number: ORDER_NUMBER, status: 'PLACED', version: '3' } as OrderRow;
  jest
    .mocked(findByOrderNumber)
    .mockResolvedValueOnce(placed)
    .mockResolvedValue({ ...placed, ...later });
}

// The carrier books TRK-000001 and answers a cancel with the given status.
function carrierBooks(cancelStatus = 200) {
  return jest.spyOn(global, 'fetch').mockImplementation((url) => {
    const cancel = (url as string).endsWith('/cancel');
    const body = cancel ? {} : { trackingNumber: 'TRK-000001' };
    return Promise.resolve(new Response(JSON.stringify(body), { status: cancel ? cancelStatus : 201 }));
  });
}

const cancelledShipments = (carrier: ReturnType<typeof carrierBooks>) =>
  carrier.mock.calls.map(([url]) => url as string).filter((url) => url.endsWith('/cancel'));

const CANCEL_URL = 'http://localhost:9001/carrier/api/shipments/TRK-000001/cancel';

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

  it('reports a conflict and cancels the shipment when the order changed while it was saved', async () => {
    givenOrder('PLACED');
    const carrier = carrierBooks();
    jest.mocked(markOrderShipped).mockResolvedValue(false);

    expect((await ship()).status).toBe(409);
    expect(cancelledShipments(carrier)).toEqual([CANCEL_URL]);
  });

  it('cancels the shipment of an order cancelled while the carrier was asked', async () => {
    orderThen({ status: 'CANCELLED' });
    const carrier = carrierBooks();

    expect((await ship()).status).toBe(409);
    expect(markOrderShipped).not.toHaveBeenCalled();
    expect(cancelledShipments(carrier)).toEqual([CANCEL_URL]);
  });

  it('cancels the shipment when the shipped order cannot be saved', async () => {
    givenOrder('PLACED');
    const carrier = carrierBooks();
    jest.mocked(markOrderShipped).mockRejectedValue(new Error('database down'));

    expect((await ship()).status).toBe(500);
    expect(cancelledShipments(carrier)).toEqual([CANCEL_URL]);
  });

  it('cancels the shipment when the order cannot be read back', async () => {
    givenOrder('PLACED');
    jest
      .mocked(findByOrderNumber)
      .mockResolvedValueOnce({ order_number: ORDER_NUMBER, status: 'PLACED', version: '3' } as OrderRow)
      .mockRejectedValue(new Error('database down'));
    const carrier = carrierBooks();

    expect((await ship()).status).toBe(500);
    expect(cancelledShipments(carrier)).toEqual([CANCEL_URL]);
  });

  it('keeps the shipment when another request already shipped the order with it', async () => {
    orderThen({ status: 'SHIPPED', tracking_number: 'TRK-000001' });
    const carrier = carrierBooks();

    expect((await ship()).status).toBe(409);
    expect(cancelledShipments(carrier)).toEqual([]);
  });

  it('logs a cancel the carrier refuses, and still reports the conflict', async () => {
    orderThen({ status: 'CANCELLED' });
    carrierBooks(503);
    const log = jest.spyOn(logger, 'error').mockImplementation(() => undefined);

    expect((await ship()).status).toBe(409);
    expect(log).toHaveBeenCalledWith(
      `Failed to cancel shipment TRK-000001 of order ${ORDER_NUMBER} at the carrier`,
      expect.objectContaining({ status: 503 })
    );
  });

  it('reports an order that does not exist', async () => {
    jest.mocked(findByOrderNumber).mockResolvedValue(null);

    const response = await ship();

    expect(response.status).toBe(404);
    expect(await detailOf(response)).toBe('Order ORD-1 does not exist.');
  });
});
