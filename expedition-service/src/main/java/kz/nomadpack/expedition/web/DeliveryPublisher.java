package kz.nomadpack.expedition.web;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.nomadpack.common.CheckpointEvent;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
class DeliveryPublisher {
    private final KafkaTemplate<String,String> kafka;
    private final ObjectMapper json;

    DeliveryPublisher(KafkaTemplate<String,String> kafka, ObjectMapper json) {
        this.kafka = kafka;
        this.json = json;
    }

    @PostMapping("/api/v1/expeditions/checkpoint-events")
    @ResponseStatus(HttpStatus.ACCEPTED)
    CheckpointEvent send(@AuthenticationPrincipal Jwt user, @RequestHeader("X-Correlation-Id") String correlation) throws Exception {
        var event = new CheckpointEvent(UUID.randomUUID(), UUID.fromString(user.getSubject()), correlation);
        kafka.send(CheckpointEvent.TOPIC, event.id().toString(), json.writeValueAsString(event)).get(10, TimeUnit.SECONDS);
        return event;
    }
}
