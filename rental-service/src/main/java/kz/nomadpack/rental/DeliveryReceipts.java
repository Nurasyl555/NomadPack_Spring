package kz.nomadpack.rental;

import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import kz.nomadpack.common.CheckpointEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
class DeliveryReceipts {
    private final JdbcTemplate db;
    private final ObjectMapper json;

    DeliveryReceipts(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    @KafkaListener(topics = CheckpointEvent.TOPIC, groupId = "rental-checkpoint")
    void receive(String payload) throws Exception {
        var e = json.readValue(payload, CheckpointEvent.class);
        db.update("INSERT INTO checkpoint_receipt VALUES (?, ?, ?) ON CONFLICT (id) DO NOTHING",
                e.id(), e.userId(), e.correlationId());
    }

    @GetMapping("/api/v1/rentals/checkpoint-events/{id}")
    ResponseEntity<CheckpointEvent> receipt(@PathVariable("id") UUID id, @AuthenticationPrincipal Jwt user) {
        var owner = UUID.fromString(user.getSubject());
        var matches = db.query("SELECT correlation_id FROM checkpoint_receipt WHERE id=? AND user_id=?",
                (rs, i) -> new CheckpointEvent(id, owner, rs.getString(1)), id, owner);
        return ResponseEntity.of(matches.stream().findFirst());
    }
}
