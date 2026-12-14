package com.mycompany.myshop.testkit.driver.adapter.events;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mycompany.myshop.testkit.driver.port.events.OrderPlacedEvent;
import com.mycompany.myshop.testkit.driver.port.events.OrderPlacedEventsDriver;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Consumes {@code order-placed} straight from the stack's Kafka broker (its EXTERNAL listener on the host).
 * Each wait reads the topic from the start with a fresh consumer group and matches on the message key, which is
 * the order number, so it finds the event whether it was published before or during the wait.
 */
public class KafkaOrderPlacedEventsDriver implements OrderPlacedEventsDriver {

    public static final String TOPIC = "order-placed";
    private static final Duration POLL_INTERVAL = Duration.ofMillis(500);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final String bootstrapServers;

    public KafkaOrderPlacedEventsDriver(String bootstrapServers) {
        this.bootstrapServers = bootstrapServers;
    }

    @Override
    public Optional<OrderPlacedEvent> awaitOrderPlaced(String orderNumber, Duration timeout) {
        Map<String, Object> settings = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ConsumerConfig.GROUP_ID_CONFIG, "system-test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        try (var consumer = new KafkaConsumer<>(settings, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(TOPIC));
            var deadline = Instant.now().plus(timeout);
            while (Instant.now().isBefore(deadline)) {
                for (var message : consumer.poll(POLL_INTERVAL)) {
                    if (orderNumber.equals(message.key())) {
                        return Optional.of(read(message.value()));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static OrderPlacedEvent read(String value) {
        try {
            return OBJECT_MAPPER.readValue(value, OrderPlacedEvent.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Unreadable OrderPlaced message: " + value, e);
        }
    }

    @Override
    public void close() {
        // Each wait opens and closes its own consumer.
    }
}
