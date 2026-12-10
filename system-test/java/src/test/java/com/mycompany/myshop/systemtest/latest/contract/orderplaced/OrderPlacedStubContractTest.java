package com.mycompany.myshop.systemtest.latest.contract.orderplaced;

import au.com.dius.pact.consumer.MessagePactBuilder;
import au.com.dius.pact.consumer.dsl.PactDslJsonBody;
import au.com.dius.pact.consumer.junit5.PactConsumerTestExt;
import au.com.dius.pact.consumer.junit5.PactTestFor;
import au.com.dius.pact.consumer.junit5.ProviderType;
import au.com.dius.pact.core.model.PactSpecVersion;
import au.com.dius.pact.core.model.annotations.Pact;
import au.com.dius.pact.core.model.annotations.PactDirectory;
import au.com.dius.pact.core.model.messaging.Message;
import au.com.dius.pact.core.model.messaging.MessagePact;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Consumer-side Pact message contract for the OrderPlaced event (docs/events/order-placed.md):
 * what the Notification system expects shop to publish on the order-placed topic. The Pact
 * message mock stands in for the Kafka broker, so the test needs no running stack. The pact
 * is written to contracts/notification-shop.json; the shop side verifies it.
 */
@ExtendWith(PactConsumerTestExt.class)
@PactTestFor(providerName = "shop", providerType = ProviderType.ASYNCH, pactVersion = PactSpecVersion.V3)
@PactDirectory("../../contracts")
class OrderPlacedStubContractTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Pact(consumer = "notification")
    MessagePact orderPlaced(MessagePactBuilder builder) {
        var body = new PactDslJsonBody()
                .stringType("eventId", OrderPlacedExample.EVENT_ID)
                .stringValue("eventType", OrderPlacedExample.EVENT_TYPE)
                .stringType("occurredAt", OrderPlacedExample.OCCURRED_AT)
                .stringType("orderNumber", OrderPlacedExample.ORDER_NUMBER);
        return builder
                .expectsToReceive(OrderPlacedExample.DESCRIPTION)
                .withMetadata(Map.of("contentType", "application/json", "topic", OrderPlacedExample.TOPIC))
                .withContent(body)
                .toPact();
    }

    @Test
    void shouldReceiveOrderPlacedEventWithTheOrderNumber(List<Message> messages) throws IOException {
        assertThat(messages).hasSize(1);
        var event = JSON.readTree(messages.get(0).contentsAsBytes());

        assertThat(text(event, "eventType")).isEqualTo(OrderPlacedExample.EVENT_TYPE);
        assertThat(text(event, "orderNumber")).isEqualTo(OrderPlacedExample.ORDER_NUMBER);
        assertThat(text(event, "eventId")).isNotBlank();
        assertThat(text(event, "occurredAt")).isNotBlank();
    }

    private static String text(JsonNode event, String field) {
        var node = event.get(field);
        assertThat(node).as(field).isNotNull();
        return node.asText();
    }
}
