package kz.nomadpack.rental.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import kz.nomadpack.common.events.RentalConfirmedEvent;
import kz.nomadpack.common.events.RentalRejectedEvent;
import kz.nomadpack.rental.mapper.RentalMapper;
import kz.nomadpack.rental.persistence.RentalOrderEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class RentalEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RentalEventPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final RentalMapper mapper;

    public RentalEventPublisher(KafkaTemplate<String, String> kafka, ObjectMapper json, RentalMapper mapper) {
        this.kafka = kafka;
        this.json = json;
        this.mapper = mapper;
    }

    public void publishConfirmed(RentalOrderEntity order, String correlationId) {
        var event = RentalConfirmedEvent.of(
                UUID.randomUUID(),
                Instant.now(),
                correlationId,
                order.getExpeditionId(),
                order.getId(),
                order.getTotalAmount(),
                mapper.toEventItems(order)
        );
        send(RentalConfirmedEvent.TOPIC, order.getExpeditionId().toString(), event);
        log.info("Published RentalConfirmedEvent for expeditionId={} rentalOrderId={}",
                order.getExpeditionId(), order.getId());
    }

    public void publishRejected(UUID expeditionId, String reason, String correlationId) {
        var event = RentalRejectedEvent.of(
                UUID.randomUUID(),
                Instant.now(),
                correlationId,
                expeditionId,
                reason
        );
        send(RentalRejectedEvent.TOPIC, expeditionId.toString(), event);
        log.info("Published RentalRejectedEvent for expeditionId={} reason={}", expeditionId, reason);
    }

    private void send(String topic, String key, Object payload) {
        try {
            String raw = json.writeValueAsString(payload);
            kafka.send(topic, key, raw).get(10, TimeUnit.SECONDS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize Kafka event", e);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to publish Kafka event to topic " + topic, e);
        }
    }
}
