import { KafkaJS } from '@confluentinc/kafka-javascript';
import { inTransaction } from './db';
import { logger } from './logger';
import { CONTENT_TYPE, ORDER_PLACED_TOPIC, orderPlacedRecord } from './order-placed-message';
import { kafkaBootstrapServers, ORDER_PLACED_EVENT_TYPE, pgOutbox, relayBatch, type OutboxEventHandler } from './outbox';

const DEFAULT_POLL_INTERVAL_MS = 2000;
const STARTED = Symbol.for('myshop.outboxRelay');

/**
 * Publishes OrderPlaced to the order-placed topic. The send waits for the broker's acknowledgement: a failure
 * throws, so the relay leaves the event unsent and retries it.
 */
export function orderPlacedKafkaHandler(producer: Pick<KafkaJS.Producer, 'send'>): OutboxEventHandler {
  return async (event) => {
    const { key, value } = orderPlacedRecord(event);
    await producer.send({
      topic: ORDER_PLACED_TOPIC,
      messages: [{ key, value, headers: { 'Content-Type': CONTENT_TYPE } }],
    });
  };
}

/**
 * Polls the outbox every OUTBOX_RELAY_INTERVAL_MS (default 2s) and publishes OrderPlaced to Kafka, when
 * KAFKA_BOOTSTRAP_SERVERS is set; without a broker (the Cloud Run stages) it does nothing. Polls never overlap.
 */
export function startOutboxRelay(): void {
  const bootstrapServers = kafkaBootstrapServers();
  const registry = globalThis as Record<symbol, unknown>;
  if (!bootstrapServers || registry[STARTED]) {
    return;
  }
  registry[STARTED] = true;
  const configured = Number(process.env.OUTBOX_RELAY_INTERVAL_MS);
  const intervalMs = Number.isFinite(configured) && configured > 0 ? configured : DEFAULT_POLL_INTERVAL_MS;
  const producer = new KafkaJS.Kafka({
    kafkaJS: { brokers: bootstrapServers.split(','), logLevel: KafkaJS.logLevel.ERROR },
  }).producer();
  const handlers = new Map([[ORDER_PLACED_EVENT_TYPE, orderPlacedKafkaHandler(producer)]]);
  let connected: Promise<void> | undefined;

  const poll = async (): Promise<void> => {
    try {
      connected ??= producer.connect();
      await connected;
      while ((await relayBatch((work) => inTransaction((db) => work(pgOutbox(db))), handlers)) > 0) {
        // Drain the backlog before waiting again.
      }
    } catch (error) {
      connected = undefined;
      logger.warn(`Outbox relay poll failed; retrying next interval: ${String(error)}`);
    } finally {
      setTimeout(() => void poll(), intervalMs).unref();
    }
  };
  setTimeout(() => void poll(), intervalMs).unref();
}
