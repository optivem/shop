import { randomUUID } from 'node:crypto';
import { KafkaJS } from '@confluentinc/kafka-javascript';
import type { OrderPlacedEvent } from '../../port/events/order-placed-event.js';
import type { OrderPlacedEventsDriver } from '../../port/events/order-placed-events-driver.js';

export const TOPIC = 'order-placed';
const POLL_INTERVAL_MS = 500;

/**
 * Consumes order-placed straight from the stack's Kafka broker (its EXTERNAL listener on the host).
 * Each wait reads the topic from the start with a fresh consumer group and matches on the message key, which is
 * the order number, so it finds the event whether it was published before or during the wait.
 */
export class KafkaOrderPlacedEventsDriver implements OrderPlacedEventsDriver {
  constructor(private readonly bootstrapServers: string) {}

  async awaitOrderPlaced(orderNumber: string, timeoutMs: number): Promise<OrderPlacedEvent | undefined> {
    const kafka = new KafkaJS.Kafka({
      kafkaJS: { brokers: this.bootstrapServers.split(','), logLevel: KafkaJS.logLevel.ERROR },
    });
    const consumer = kafka.consumer({
      kafkaJS: { groupId: `system-test-${randomUUID()}`, fromBeginning: true, autoCommit: false },
    });
    let found: OrderPlacedEvent | undefined;
    await consumer.connect();
    try {
      await consumer.subscribe({ topics: [TOPIC] });
      await consumer.run({
        eachMessage: ({ message }) => {
          if (found === undefined && message.key?.toString() === orderNumber) {
            found = read(message.value?.toString() ?? '');
          }
          return Promise.resolve();
        },
      });
      const deadline = Date.now() + timeoutMs;
      while (found === undefined && Date.now() < deadline) {
        await new Promise((resolve) => setTimeout(resolve, POLL_INTERVAL_MS));
      }
    } finally {
      await consumer.disconnect();
    }
    return found;
  }

  async close(): Promise<void> {
    // Each wait opens and closes its own consumer.
  }
}

function read(value: string): OrderPlacedEvent {
  try {
    return JSON.parse(value) as OrderPlacedEvent;
  } catch (e) {
    throw new Error(`Unreadable OrderPlaced message: ${value}`, { cause: e });
  }
}
