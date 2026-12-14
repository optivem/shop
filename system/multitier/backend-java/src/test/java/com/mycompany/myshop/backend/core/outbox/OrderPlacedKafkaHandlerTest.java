package com.mycompany.myshop.backend.core.outbox;

import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderPlacedKafkaHandlerTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Test
    void publishesTheDocumentedMessageKeyedByTheOrderNumber() throws Exception {
        var producer = new MockProducer<>(true, null, new StringSerializer(), new StringSerializer());
        var handler = new OrderPlacedKafkaHandler(producer, objectMapper, Duration.ofSeconds(1));
        var event = event("ORD-1001", Instant.parse("2026-12-10T09:30:00Z"));

        handler.handle(event);

        assertThat(producer.history()).hasSize(1);
        var sent = producer.history().get(0);
        assertThat(sent.topic()).isEqualTo("order-placed");
        assertThat(sent.key()).isEqualTo("ORD-1001");
        var value = objectMapper.readTree(sent.value());
        assertThat(value.get("eventId").asString()).isEqualTo(event.id().toString());
        assertThat(value.get("eventType").asString()).isEqualTo("OrderPlaced");
        assertThat(value.get("occurredAt").asString()).isEqualTo("2026-12-10T09:30:00Z");
        assertThat(value.get("orderNumber").asString()).isEqualTo("ORD-1001");
        assertThat(new String(sent.headers().lastHeader("Content-Type").value(), StandardCharsets.UTF_8))
                .isEqualTo("application/json");
    }

    @Test
    void aFailedSendThrowsSoTheRelayRetries() {
        var producer = new MockProducer<>(false, null, new StringSerializer(), new StringSerializer());
        var handler = new OrderPlacedKafkaHandler(producer, objectMapper, Duration.ofMillis(50));

        assertThatThrownBy(() -> handler.handle(event("ORD-1002", Instant.parse("2026-12-10T09:30:00Z"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("order-placed");
    }

    private OutboxEvent event(String orderNumber, Instant placedAt) {
        var payload = objectMapper.writeValueAsString(
                new OrderPlaced(orderNumber, "SKU-1", 2, new BigDecimal("20.00"), placedAt));
        return new OutboxEvent(UUID.randomUUID(), OrderPlaced.AGGREGATE_TYPE, orderNumber, OrderPlaced.EVENT_TYPE, payload, 0);
    }
}
