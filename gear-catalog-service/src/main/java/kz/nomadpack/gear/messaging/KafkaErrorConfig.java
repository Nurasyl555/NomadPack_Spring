package kz.nomadpack.gear.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import kz.nomadpack.common.events.RentalConfirmedEvent;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Retry + Dead-Letter Topic для консьюмера PackedGearListener.
 * Spring Boot сам подключает бин DefaultErrorHandler к стандартной фабрике листенеров.
 */
@Configuration
class KafkaErrorConfig {

    @Bean
    NewTopic rentalResultsDlt() {
        return TopicBuilder.name(RentalConfirmedEvent.TOPIC + ".DLT").partitions(3).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka,
                                          @Value("${nomadpack.kafka.retry-attempts:2}") long attempts,
                                          @Value("${nomadpack.kafka.retry-backoff-ms:500}") long backoffMs) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", record.partition()));
        var handler = new DefaultErrorHandler(recoverer, new FixedBackOff(backoffMs, attempts));
        // Битый JSON повтором не починится: сразу в DLT.
        // IllegalStateException («нет остатка / нет вещи») остаётся повторяемым.
        handler.addNotRetryableExceptions(JsonProcessingException.class, IllegalArgumentException.class);
        return handler;
    }
}