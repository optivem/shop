import {
  Injectable,
  Logger,
  type OnApplicationBootstrap,
  type OnApplicationShutdown,
} from '@nestjs/common';
import { KafkaJS } from '@confluentinc/kafka-javascript';
import { DataSource } from 'typeorm';
import {
  CONTENT_TYPE,
  ORDER_PLACED_TOPIC,
  orderPlacedRecord,
} from './order-placed-message';
import {
  kafkaBootstrapServers,
  ORDER_PLACED_EVENT_TYPE,
  relayBatch,
  typeOrmOutbox,
  type OutboxEventHandler,
} from './outbox';

const DEFAULT_POLL_INTERVAL_MS = 2000;

/**
 * Publishes OrderPlaced to the order-placed topic. The send waits for the broker's acknowledgement:
 * a failure throws, so the relay leaves the event unsent and retries it.
 */
export function orderPlacedKafkaHandler(
  producer: Pick<KafkaJS.Producer, 'send'>,
): OutboxEventHandler {
  return async (event) => {
    const { key, value } = orderPlacedRecord(event);
    await producer.send({
      topic: ORDER_PLACED_TOPIC,
      messages: [{ key, value, headers: { 'Content-Type': CONTENT_TYPE } }],
    });
  };
}

/**
 * Polls the outbox every OUTBOX_RELAY_INTERVAL_MS (default 2s) and publishes OrderPlaced to Kafka,
 * when KAFKA_BOOTSTRAP_SERVERS is set; without a broker (the Cloud Run stages) it does nothing.
 * Polls never overlap, and the timer is unref'd so it never keeps the process alive.
 */
@Injectable()
export class OutboxRelayScheduler
  implements OnApplicationBootstrap, OnApplicationShutdown
{
  private readonly logger = new Logger(OutboxRelayScheduler.name);
  private timer?: NodeJS.Timeout;
  private producer?: KafkaJS.Producer;
  private connected?: Promise<void>;
  private stopped = false;

  constructor(private readonly dataSource: DataSource) {}

  onApplicationBootstrap(): void {
    const bootstrapServers = kafkaBootstrapServers();
    if (!bootstrapServers) {
      return;
    }
    this.producer = new KafkaJS.Kafka({
      kafkaJS: {
        brokers: bootstrapServers.split(','),
        logLevel: KafkaJS.logLevel.ERROR,
      },
    }).producer();
    this.schedule();
  }

  async onApplicationShutdown(): Promise<void> {
    this.stopped = true;
    clearTimeout(this.timer);
    if (this.connected) {
      await this.producer?.disconnect().catch(() => undefined);
    }
  }

  private schedule(): void {
    if (this.stopped) {
      return;
    }
    const configured = Number(process.env.OUTBOX_RELAY_INTERVAL_MS);
    const intervalMs =
      Number.isFinite(configured) && configured > 0
        ? configured
        : DEFAULT_POLL_INTERVAL_MS;
    this.timer = setTimeout(() => void this.poll(), intervalMs);
    this.timer.unref();
  }

  private async poll(): Promise<void> {
    const producer = this.producer;
    if (!producer) {
      return;
    }
    try {
      this.connected ??= producer.connect();
      await this.connected;
      const handlers = new Map([
        [ORDER_PLACED_EVENT_TYPE, orderPlacedKafkaHandler(producer)],
      ]);
      while (
        (await relayBatch(
          (work) =>
            this.dataSource.transaction((manager) =>
              work(typeOrmOutbox(manager)),
            ),
          handlers,
          (message, final, error) =>
            final
              ? this.logger.error(message, String(error))
              : this.logger.warn(message),
        )) > 0
      ) {
        // Drain the backlog before waiting again.
      }
    } catch (error) {
      this.connected = undefined;
      this.logger.warn(
        `Outbox relay poll failed; retrying next interval: ${String(error)}`,
      );
    } finally {
      this.schedule();
    }
  }
}
