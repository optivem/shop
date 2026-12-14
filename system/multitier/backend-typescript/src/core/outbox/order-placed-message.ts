import {
  ORDER_PLACED_EVENT_TYPE,
  type OrderPlaced,
  type OutboxEvent,
} from './outbox';

export const ORDER_PLACED_TOPIC = 'order-placed';
export const CONTENT_TYPE = 'application/json';

/** The message value, in the field order of docs/events/order-placed.md. */
export interface OrderPlacedMessage {
  eventId: string;
  eventType: string;
  occurredAt: string;
  orderNumber: string;
}

/** The Kafka record for an OrderPlaced outbox event: the order number is the key; the outbox id is the eventId. */
export function orderPlacedRecord(event: OutboxEvent): {
  key: string;
  value: string;
} {
  const placed = readOrderPlaced(event.payload);
  const message: OrderPlacedMessage = {
    eventId: event.id,
    eventType: ORDER_PLACED_EVENT_TYPE,
    occurredAt: new Date(placed.placedAt).toISOString(),
    orderNumber: placed.orderNumber,
  };
  return { key: placed.orderNumber, value: JSON.stringify(message) };
}

function readOrderPlaced(payload: unknown): OrderPlaced {
  const value =
    typeof payload === 'string' ? (JSON.parse(payload) as unknown) : payload;
  if (
    typeof value !== 'object' ||
    value === null ||
    typeof (value as OrderPlaced).orderNumber !== 'string' ||
    typeof (value as OrderPlaced).placedAt !== 'string'
  ) {
    throw new Error(`Unreadable ${ORDER_PLACED_EVENT_TYPE} payload`);
  }
  return value as OrderPlaced;
}
