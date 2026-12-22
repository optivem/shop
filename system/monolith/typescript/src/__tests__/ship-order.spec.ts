import type { NextRequest } from 'next/server';
import { POST } from '@/app/api/orders/[orderNumber]/ship/route';
import { findByOrderNumber, markOrderShipped, withLockedOrder, type OrderRow } from '@/lib/db';
import { logger } from '@/lib/logger';
import { resetExternalCallPolicies } from '@/lib/resilience';

jest.mock('@/lib/db', () => ({
  findByOrderNumber: jest.fn(),
  markOrderShipped: jest.fn(),
  withLockedOrder: jest.fn(),
}));

const ORDER_NUMBER = 'ORD-1';

function givenOrder(status: OrderRow['status']): void {
  jest.mocked(findByOrderNumber).mockResolvedValue({ order_number: ORDER_NUMBER, status, version: '3' } as OrderRow);
}

function carrierAnswers(status: number, body: unknown = {}) {
  return jest
    .spyOn(global, 'fetch')
    .mockImplementation(() => Promise.resolve(new Response(JSON.stringify(body), { status })));
}

const bumpVersion = jest.fn(() => Promise.resolve());

/** The row found when it is locked to release a shipment. */
function givenLockedOrder(trackingNumber: string | null): void {
  jest.mocked(withLockedOrder).mockImplementation((_orderNumber, work) => work({ trackingNumber, bumpVersion }));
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
  bumpVersion.mockClear();
  jest.mocked(withLockedOrder).mockReset();
  givenLockedOrder(null);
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

  it('reports a conflict and cancels the shipment when the order changed during the carrier call', async () => {
    givenOrder('PLACED');
    const carrier = carrierBooks();
    jest.mocked(markOrderShipped).mockResolvedValue(false);

    expect((await ship()).status).toBe(409);
    expect(bumpVersion).toHaveBeenCalled();
    expect(cancelledShipments(carrier)).toEqual([CANCEL_URL]);
  });

  it('cancels the shipment when the shipped order cannot be saved', async () => {
    givenOrder('PLACED');
    const carrier = carrierBooks();
    jest.mocked(markOrderShipped).mockRejectedValue(new Error('database down'));

    expect((await ship()).status).toBe(500);
    expect(cancelledShipments(carrier)).toEqual([CANCEL_URL]);
  });

  it('does not cancel when the order cannot be locked, and logs it', async () => {
    givenOrder('PLACED');
    const carrier = carrierBooks();
    jest.mocked(markOrderShipped).mockRejectedValue(new Error('database down'));
    jest.mocked(withLockedOrder).mockRejectedValue(new Error('database still down'));
    const log = jest.spyOn(logger, 'error').mockImplementation(() => undefined);

    expect((await ship()).status).toBe(500);
    expect(cancelledShipments(carrier)).toEqual([]);
    expect(log).toHaveBeenCalledWith(
      `Could not update order ${ORDER_NUMBER} while releasing shipment TRK-000001`,
      expect.objectContaining({ message: 'database still down' })
    );
  });

  it('keeps the shipment when another request already shipped the order with it', async () => {
    givenOrder('PLACED');
    jest.mocked(markOrderShipped).mockResolvedValue(false);
    givenLockedOrder('TRK-000001');
    const carrier = carrierBooks();

    expect((await ship()).status).toBe(409);
    expect(bumpVersion).not.toHaveBeenCalled();
    expect(cancelledShipments(carrier)).toEqual([]);
  });

  it('logs a cancel the carrier refuses, and still reports the conflict', async () => {
    givenOrder('PLACED');
    jest.mocked(markOrderShipped).mockResolvedValue(false);
    carrierBooks(503);
    const log = jest.spyOn(logger, 'error').mockImplementation(() => undefined);

    expect((await ship()).status).toBe(409);
    expect(log).toHaveBeenCalledWith(
      `Failed to cancel shipment TRK-000001 of order ${ORDER_NUMBER} at the carrier`,
      expect.objectContaining({ status: 503 })
    );
  });

  it('never leaves the order shipped with a shipment that a failed concurrent ship cancelled', async () => {
    let row = { order_number: ORDER_NUMBER, status: 'PLACED', version: '3', tracking_number: null } as OrderRow;
    const bump = () => (row = { ...row, version: String(Number(row.version) + 1) });
    jest.mocked(findByOrderNumber).mockImplementation(() => Promise.resolve({ ...row }));
    jest.mocked(markOrderShipped).mockImplementation((order, trackingNumber) => {
      const unchanged = order.version === row.version;
      if (unchanged) {
        bump();
        row = { ...row, status: 'SHIPPED', tracking_number: trackingNumber };
      }
      return Promise.resolve(unchanged);
    });
    jest.mocked(withLockedOrder).mockImplementation((_orderNumber, work) =>
      work({ trackingNumber: row.tracking_number, bumpVersion: () => Promise.resolve(void bump()) })
    );
    const cancelled: string[] = [];
    // B's answer to the create is held back until A has failed and compensated.
    let answerB = () => undefined as void;
    let bAsked = () => undefined as void;
    const bIsAsking = new Promise<void>((resolve) => (bAsked = resolve));
    const booked = () => new Response(JSON.stringify({ trackingNumber: 'TRK-000001' }), { status: 201 });
    let creates = 0;
    jest.spyOn(global, 'fetch').mockImplementation((url) => {
      if ((url as string).endsWith('/cancel')) {
        cancelled.push('TRK-000001');
        return Promise.resolve(new Response('{}', { status: 200 }));
      }
      if (creates++ > 0) {
        return Promise.resolve(booked());
      }
      bAsked();
      return new Promise<Response>((resolve) => (answerB = () => resolve(booked())));
    });

    const b = ship();
    await bIsAsking;
    jest.mocked(markOrderShipped).mockRejectedValueOnce(new Error('connection lost'));
    expect((await ship()).status).toBe(500);
    answerB();

    expect((await b).status).toBe(409);
    expect(cancelled).toContain('TRK-000001');
    expect(row.status).toBe('PLACED');
  });

  it('reports an order that does not exist', async () => {
    jest.mocked(findByOrderNumber).mockResolvedValue(null);

    const response = await ship();

    expect(response.status).toBe(404);
    expect(await detailOf(response)).toBe('Order ORD-1 does not exist.');
  });
});
