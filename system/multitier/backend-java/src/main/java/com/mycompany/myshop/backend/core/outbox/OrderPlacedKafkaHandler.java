package com.mycompany.myshop.backend.core.outbox;

import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Publishes {@link OrderPlaced} to the {@code order-placed} Kafka topic in the documented shape
 * (docs/events/order-placed.md): the order number is the message key, the value is
 * {@code {eventId, eventType, occurredAt, orderNumber}} as JSON. The outbox event id is the
 * {@code eventId}, so a redelivered event keeps its id and consumers deduplicate on it.
 *
 * <p>The send waits for the broker's acknowledgement: a failure throws, so the relay leaves the event
 * unsent and retries it. Registered only when a broker is configured (see KafkaConfig).
 */
public class OrderPlacedKafkaHandler implements OutboxEventHandler {

    public static final String TOPIC = "order-placed";
    static final String CONTENT_TYPE_HEADER = "Content-Type";
    static final String CONTENT_TYPE = "application/json";

    private final Producer<String, String> producer;
    private final ObjectMapper objectMapper;
    private final Duration sendTimeout;

    public OrderPlacedKafkaHandler(Producer<String, String> producer, ObjectMapper objectMapper, Duration sendTimeout) {
        this.producer = producer;
        this.objectMapper = objectMapper;
        this.sendTimeout = sendTimeout;
    }

    @Override
    public String eventType() {
        return OrderPlaced.EVENT_TYPE;
    }

    @Override
    public void handle(OutboxEvent event) {
        var placed = read(event.payload());
        var message = new Message(event.id().toString(), OrderPlaced.EVENT_TYPE, placed.placedAt().toString(), placed.orderNumber());
        var record = new ProducerRecord<>(TOPIC, placed.orderNumber(), write(message));
        record.headers().add(CONTENT_TYPE_HEADER, CONTENT_TYPE.getBytes(StandardCharsets.UTF_8));
        try {
            producer.send(record).get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing " + OrderPlaced.EVENT_TYPE + " " + event.id(), e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Could not publish " + OrderPlaced.EVENT_TYPE + " " + event.id() + " to " + TOPIC, e);
        }
    }

    private OrderPlaced read(String payload) {
        try {
            return objectMapper.readValue(payload, OrderPlaced.class);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Unreadable " + OrderPlaced.EVENT_TYPE + " payload", e);
        }
    }

    private String write(Message message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (JacksonException e) {
            throw new IllegalStateException("Could not serialize the " + OrderPlaced.EVENT_TYPE + " message", e);
        }
    }

    /** The message value, in the field order of docs/events/order-placed.md. */
    public record Message(String eventId, String eventType, String occurredAt, String orderNumber) {
    }
}
