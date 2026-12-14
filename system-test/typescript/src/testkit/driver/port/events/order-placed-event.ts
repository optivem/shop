/** An OrderPlaced message as read from the order-placed topic (docs/events/order-placed.md). */
export interface OrderPlacedEvent {
  eventId: string;
  eventType: string;
  occurredAt: string;
  orderNumber: string;
}
