package com.mycompany.myshop.backend.config;

import com.mycompany.myshop.backend.core.outbox.OrderPlacedKafkaHandler;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Map;

// The Kafka publisher of the OrderPlaced event (docs/events/order-placed.md). Only active when
// kafka.bootstrap-servers (env KAFKA_BOOTSTRAP_SERVERS) is set: a stage with no broker registers no
// Kafka handler, and the outbox keeps delivering to the other handlers. The timeouts are short so a
// broker that is down fails the delivery quickly and the relay's backoff takes over.
@Configuration
@ConditionalOnExpression("!'${kafka.bootstrap-servers:}'.isBlank()")
public class KafkaConfig {

    private static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);

    @Bean(destroyMethod = "close")
    public Producer<String, String> orderPlacedProducer(@Value("${kafka.bootstrap-servers}") String bootstrapServers) {
        Map<String, Object> settings = Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ProducerConfig.ACKS_CONFIG, "all",
                ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true,
                ProducerConfig.MAX_BLOCK_MS_CONFIG, 5000,
                ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 4000,
                ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 8000);
        return new KafkaProducer<>(settings, new StringSerializer(), new StringSerializer());
    }

    @Bean
    public OrderPlacedKafkaHandler orderPlacedKafkaHandler(Producer<String, String> orderPlacedProducer, ObjectMapper objectMapper) {
        return new OrderPlacedKafkaHandler(orderPlacedProducer, objectMapper, SEND_TIMEOUT);
    }
}
