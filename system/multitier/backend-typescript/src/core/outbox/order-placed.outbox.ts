import { Injectable } from '@nestjs/common';
import type { EntityManager } from 'typeorm';
import {
  appendToOutbox,
  kafkaBootstrapServers,
  ORDER_AGGREGATE_TYPE,
  ORDER_PLACED_EVENT_TYPE,
  type OrderPlaced,
} from './outbox';

/**
 * Records OrderPlaced in the order's transaction when a broker is configured. A stage with no
 * broker (KAFKA_BOOTSTRAP_SERVERS unset) writes no row, since nothing would ever relay it.
 */
@Injectable()
export class OrderPlacedOutbox {
  async append(manager: EntityManager, placed: OrderPlaced): Promise<void> {
    if (!kafkaBootstrapServers()) {
      return;
    }
    await appendToOutbox(
      manager,
      ORDER_AGGREGATE_TYPE,
      placed.orderNumber,
      ORDER_PLACED_EVENT_TYPE,
      placed,
    );
  }
}
