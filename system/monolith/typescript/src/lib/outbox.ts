import { randomUUID } from 'node:crypto';
import type { Queryable } from './db';
import { logger } from './logger';

/** The event a placed order publishes through the outbox (docs/events/order-placed.md is the message it becomes). */
export interface OrderPlaced {
  orderNumber: string;
  sku: string;
  quantity: number;
  /** The stored (rounded) total, two decimals. */
  totalPrice: string;
  /** ISO-8601, UTC. */
  placedAt: string;
}

export const ORDER_PLACED_EVENT_TYPE = 'OrderPlaced';
export const ORDER_AGGREGATE_TYPE = 'Order';

export interface OutboxEvent {
  id: string;
  aggregateType: string;
  aggregateId: string;
  eventType: string;
  /** The event body; node-postgres returns the JSONB column parsed. */
  payload: unknown;
  attempts: number;
}

/** The outbox table inside one open transaction. */
export interface OutboxTransaction {
  claimBatch(limit: number, maxAttempts: number, now: Date): Promise<OutboxEvent[]>;
  markSent(id: string, sentAt: Date): Promise<void>;
  markFailed(id: string, attempts: number, nextAttemptAt: Date, error: string): Promise<void>;
}

/** Delivers one event; it throws to leave the event unsent for a retry, so it must be idempotent. */
export type OutboxEventHandler = (event: OutboxEvent) => Promise<void>;

export interface OutboxRelaySettings {
  batchSize: number;
  maxAttempts: number;
  initialBackoffMs: number;
  backoffMultiplier: number;
}

export const DEFAULT_OUTBOX_RELAY_SETTINGS: OutboxRelaySettings = {
  batchSize: 50,
  maxAttempts: 10,
  initialBackoffMs: 1000,
  backoffMultiplier: 2,
};

export const MAX_ERROR_LENGTH = 1000;

/** The wait before the next try after `attempts` failures: initialBackoff * multiplier^(attempts - 1). */
export function backoffMs(settings: OutboxRelaySettings, attempts: number): number {
  return Math.round(settings.initialBackoffMs * Math.pow(settings.backoffMultiplier, Math.max(0, attempts - 1)));
}

/**
 * Writes one event inside the caller's transaction (`db` is the transaction's client), so it commits or rolls back
 * together with the order it was written for. Returns the event id.
 */
export async function appendToOutbox(
  db: Queryable,
  aggregateType: string,
  aggregateId: string,
  eventType: string,
  payload: unknown,
  now: Date = new Date(),
): Promise<string> {
  const id = randomUUID();
  await db.query(
    `INSERT INTO outbox (id, aggregate_type, aggregate_id, event_type, payload, created_at, attempts, next_attempt_at)
     VALUES ($1, $2, $3, $4, $5::jsonb, $6, 0, $6)`,
    [id, aggregateType, aggregateId, eventType, JSON.stringify(payload), now],
  );
  return id;
}

interface OutboxRow {
  id: string;
  aggregate_type: string;
  aggregate_id: string;
  event_type: string;
  payload: unknown;
  attempts: number;
}

/** The outbox table over the transaction's client. */
export function pgOutbox(db: Queryable): OutboxTransaction {
  return {
    async claimBatch(limit, maxAttempts, now) {
      // SKIP LOCKED lets several relays (one per instance) poll at once without taking the same row twice.
      const result = await db.query<OutboxRow>(
        `SELECT id, aggregate_type, aggregate_id, event_type, payload, attempts FROM outbox
         WHERE sent_at IS NULL AND attempts < $1 AND next_attempt_at <= $2
         ORDER BY created_at, id LIMIT $3 FOR UPDATE SKIP LOCKED`,
        [maxAttempts, now, limit],
      );
      return result.rows.map((row) => ({
        id: row.id,
        aggregateType: row.aggregate_type,
        aggregateId: row.aggregate_id,
        eventType: row.event_type,
        payload: row.payload,
        attempts: row.attempts,
      }));
    },
    async markSent(id, sentAt) {
      await db.query('UPDATE outbox SET sent_at = $1 WHERE id = $2', [sentAt, id]);
    },
    async markFailed(id, attempts, nextAttemptAt, error) {
      await db.query('UPDATE outbox SET attempts = $1, next_attempt_at = $2, last_error = $3 WHERE id = $4', [
        attempts,
        nextAttemptAt,
        error,
        id,
      ]);
    },
  };
}

/**
 * Relays one batch of due events in one transaction: lock them, hand each to its handler, mark it sent. A handler
 * that throws leaves its event unsent with attempts + 1 and a backed-off next_attempt_at; the rest of the batch
 * carries on. If the process dies before the transaction commits, the events stay unsent and are delivered again
 * (at least once). Returns how many events were claimed.
 */
export async function relayBatch(
  inTransaction: <T>(work: (outbox: OutboxTransaction) => Promise<T>) => Promise<T>,
  handlers: ReadonlyMap<string, OutboxEventHandler>,
  settings: OutboxRelaySettings = DEFAULT_OUTBOX_RELAY_SETTINGS,
  now: () => Date = () => new Date(),
): Promise<number> {
  return inTransaction(async (outbox) => {
    const batch = await outbox.claimBatch(settings.batchSize, settings.maxAttempts, now());
    for (const event of batch) {
      try {
        const handler = handlers.get(event.eventType);
        if (!handler) {
          throw new Error(`No outbox handler for event type ${event.eventType}`);
        }
        await handler(event);
        await outbox.markSent(event.id, now());
      } catch (error) {
        await recordFailure(outbox, event, error, settings, now());
      }
    }
    return batch.length;
  });
}

async function recordFailure(
  outbox: OutboxTransaction,
  event: OutboxEvent,
  error: unknown,
  settings: OutboxRelaySettings,
  now: Date,
): Promise<void> {
  const attempts = event.attempts + 1;
  const nextAttemptAt = new Date(now.getTime() + backoffMs(settings, attempts));
  await outbox.markFailed(event.id, attempts, nextAttemptAt, describe(error));
  if (attempts >= settings.maxAttempts) {
    logger.error(`Outbox event ${event.id} (${event.eventType}) failed ${attempts} times and will not be retried`, error);
  } else {
    logger.warn(`Outbox event ${event.id} (${event.eventType}) failed (attempt ${attempts} of ${settings.maxAttempts}); will retry`);
  }
}

function describe(error: unknown): string {
  const text = error instanceof Error ? `${error.name}: ${error.message}` : String(error);
  return text.length <= MAX_ERROR_LENGTH ? text : text.substring(0, MAX_ERROR_LENGTH);
}

/** The broker the OrderPlaced event is published to; unset means no publisher and no outbox rows. */
export function kafkaBootstrapServers(): string | undefined {
  const value = process.env.KAFKA_BOOTSTRAP_SERVERS?.trim();
  return value === '' ? undefined : value;
}

/**
 * Records OrderPlaced in the order's transaction when a broker is configured. A stage with no broker writes no row,
 * since nothing would ever relay it.
 */
export async function appendOrderPlaced(db: Queryable, placed: OrderPlaced): Promise<void> {
  if (!kafkaBootstrapServers()) {
    return;
  }
  await appendToOutbox(db, ORDER_AGGREGATE_TYPE, placed.orderNumber, ORDER_PLACED_EVENT_TYPE, placed);
}
