import { orderPlacedRecord } from './order-placed-message';
import {
  backoffMs,
  DEFAULT_OUTBOX_RELAY_SETTINGS,
  relayBatch,
  type OutboxEvent,
  type OutboxEventHandler,
  type OutboxTransaction,
} from './outbox';

const NOW = new Date('2026-12-10T09:30:05Z');

function event(overrides: Partial<OutboxEvent> = {}): OutboxEvent {
  return {
    id: '6f1c2b9e-3d4a-4c5b-9e8f-1a2b3c4d5e6f',
    aggregateType: 'Order',
    aggregateId: 'ORD-1001',
    eventType: 'OrderPlaced',
    payload: {
      orderNumber: 'ORD-1001',
      sku: 'BOOK-123',
      quantity: 2,
      totalPrice: '40.00',
      placedAt: '2026-12-10T09:30:00.000Z',
    },
    attempts: 0,
    ...overrides,
  };
}

function fakeOutbox(batch: OutboxEvent[]): OutboxTransaction & {
  claim: jest.Mock;
  sent: string[];
  failed: [string, number, Date, string][];
} {
  const claim = jest.fn().mockResolvedValue(batch);
  const sent: string[] = [];
  const failed: [string, number, Date, string][] = [];
  return {
    claim,
    sent,
    failed,
    claimBatch: claim,
    markSent: (id) => {
      sent.push(id);
      return Promise.resolve();
    },
    markFailed: (id, attempts, nextAttemptAt, error) => {
      failed.push([id, attempts, nextAttemptAt, error]);
      return Promise.resolve();
    },
  };
}

function run(
  outbox: OutboxTransaction,
  handlers: Map<string, OutboxEventHandler>,
) {
  return relayBatch(
    (work) => work(outbox),
    handlers,
    () => undefined,
    DEFAULT_OUTBOX_RELAY_SETTINGS,
    () => NOW,
  );
}

describe('relayBatch', () => {
  it('hands each due event to its handler and marks it sent', async () => {
    const outbox = fakeOutbox([event()]);
    const handler = jest.fn().mockResolvedValue(undefined);

    const claimed = await run(outbox, new Map([['OrderPlaced', handler]]));

    expect(claimed).toBe(1);
    expect(handler).toHaveBeenCalledWith(event());
    expect(outbox.sent).toEqual([event().id]);
    expect(outbox.claim).toHaveBeenCalledWith(50, 10, NOW);
  });

  it('leaves a failed event unsent with one more attempt and a backed-off next try', async () => {
    const outbox = fakeOutbox([event({ attempts: 2 })]);
    const handler = jest.fn().mockRejectedValue(new Error('broker down'));

    await run(outbox, new Map([['OrderPlaced', handler]]));

    expect(outbox.sent).toEqual([]);
    expect(outbox.failed).toEqual([
      [event().id, 3, new Date(NOW.getTime() + 4000), 'Error: broker down'],
    ]);
  });

  it('fails an event that has no handler', async () => {
    const outbox = fakeOutbox([event({ eventType: 'Unknown' })]);

    await run(outbox, new Map());

    expect(outbox.failed[0]?.[3]).toBe(
      'Error: No outbox handler for event type Unknown',
    );
  });

  it('carries on with the rest of the batch after a failure', async () => {
    const second = event({ id: 'second' });
    const outbox = fakeOutbox([event(), second]);
    const handler = jest
      .fn()
      .mockRejectedValueOnce(new Error('once'))
      .mockResolvedValue(undefined);

    await run(outbox, new Map([['OrderPlaced', handler]]));

    expect(outbox.sent).toEqual(['second']);
    expect(outbox.failed).toHaveLength(1);
  });
});

describe('backoffMs', () => {
  it('doubles from one second', () => {
    expect(
      [1, 2, 3].map((attempts) =>
        backoffMs(DEFAULT_OUTBOX_RELAY_SETTINGS, attempts),
      ),
    ).toEqual([1000, 2000, 4000]);
  });
});

describe('orderPlacedRecord', () => {
  it('keys the message by order number and writes the documented fields, the outbox id as eventId', () => {
    const record = orderPlacedRecord(event());

    expect(record.key).toBe('ORD-1001');
    expect(JSON.parse(record.value)).toEqual({
      eventId: '6f1c2b9e-3d4a-4c5b-9e8f-1a2b3c4d5e6f',
      eventType: 'OrderPlaced',
      occurredAt: '2026-12-10T09:30:00.000Z',
      orderNumber: 'ORD-1001',
    });
    expect(Object.keys(JSON.parse(record.value) as object)).toEqual([
      'eventId',
      'eventType',
      'occurredAt',
      'orderNumber',
    ]);
  });

  it('rejects an unreadable payload', () => {
    expect(() => orderPlacedRecord(event({ payload: { sku: 'X' } }))).toThrow(
      'Unreadable OrderPlaced payload',
    );
  });
});
