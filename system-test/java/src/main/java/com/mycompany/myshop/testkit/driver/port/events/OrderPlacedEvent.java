package com.mycompany.myshop.testkit.driver.port.events;

/** An OrderPlaced event as shop publishes it on the {@code order-placed} topic (docs/events/order-placed.md). */
public record OrderPlacedEvent(String eventId, String eventType, String occurredAt, String orderNumber) {
}
