import { fileURLToPath } from 'node:url';
import { expect, test } from '@playwright/test';
import { asynchronousBodyHandler, MatchersV3, MessageConsumerPact } from '@pact-foundation/pact';

// Consumer-side Pact message contract for the OrderPlaced event (docs/events/order-placed.md):
// what the Notification system expects shop to publish on the order-placed topic. The Pact
// message mock stands in for the Kafka broker, so the test needs no running stack. The pact
// is written to contracts/notification-shop.json; the shop side verifies it.

const DESCRIPTION = 'an OrderPlaced event';
const TOPIC = 'order-placed';
const EVENT_ID = '6f1c2b9e-3d4a-4c5b-9e8f-1a2b3c4d5e6f';
const EVENT_TYPE = 'OrderPlaced';
const OCCURRED_AT = '2026-12-10T09:30:00Z';
const ORDER_NUMBER = 'ORD-1001';

interface OrderPlacedEvent {
    eventId: string;
    eventType: string;
    occurredAt: string;
    orderNumber: string;
}

const contractsDir = fileURLToPath(new URL('../../../../../../contracts', import.meta.url));

test('shouldReceiveOrderPlacedEventWithTheOrderNumber', async () => {
    const pact = new MessageConsumerPact({
        consumer: 'notification',
        provider: 'shop',
        dir: contractsDir,
        logLevel: 'warn',
    });

    let received: OrderPlacedEvent | undefined;

    await pact
        .expectsToReceive(DESCRIPTION)
        .withMetadata({ contentType: 'application/json', topic: TOPIC })
        .withContent({
            eventId: MatchersV3.like(EVENT_ID),
            eventType: EVENT_TYPE,
            occurredAt: MatchersV3.like(OCCURRED_AT),
            orderNumber: MatchersV3.like(ORDER_NUMBER),
        })
        .verify(
            asynchronousBodyHandler((body) => {
                received = body as unknown as OrderPlacedEvent;
                return Promise.resolve();
            }),
        );

    expect(received?.eventType).toBe(EVENT_TYPE);
    expect(received?.orderNumber).toBe(ORDER_NUMBER);
    expect(received?.eventId).toBeTruthy();
    expect(received?.occurredAt).toBeTruthy();
});
