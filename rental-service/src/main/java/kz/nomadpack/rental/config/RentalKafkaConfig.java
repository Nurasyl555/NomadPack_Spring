package kz.nomadpack.rental.config;

import kz.nomadpack.common.events.ExpeditionConfirmRequestedEvent;
import kz.nomadpack.common.events.RentalConfirmedEvent;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class RentalKafkaConfig {

    @Bean
    NewTopic expeditionConfirmRequestedTopic() {
        return TopicBuilder.name(ExpeditionConfirmRequestedEvent.TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic expeditionConfirmRequestedDlt() {
        return TopicBuilder.name(ExpeditionConfirmRequestedEvent.TOPIC + ".DLT").partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic rentalProvisioningResultsTopic() {
        return TopicBuilder.name(RentalConfirmedEvent.TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic rentalProvisioningResultsDlt() {
        return TopicBuilder.name(RentalConfirmedEvent.TOPIC + ".DLT").partitions(3).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler rentalKafkaErrorHandler(KafkaTemplate<String, String> kafka, RentalProperties props) {
        var recoverer = new DeadLetterPublishingRecoverer(
                kafka,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", record.partition())
        );
        var backOff = new FixedBackOff(props.kafka().retryBackoffMs(), props.kafka().retryAttempts());
        return new DefaultErrorHandler(recoverer, backOff);
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, String> rentalKafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory,
            DefaultErrorHandler rentalKafkaErrorHandler) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, String>();
        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(rentalKafkaErrorHandler);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }
}
