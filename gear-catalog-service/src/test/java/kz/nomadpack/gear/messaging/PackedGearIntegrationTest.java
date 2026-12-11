package kz.nomadpack.gear.messaging;

import kz.nomadpack.gear.application.GearService;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import kz.nomadpack.common.events.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(properties = "JWT_SECRET=integration-test-only-32-character-secret")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
class PackedGearIntegrationTest {
    @Container @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");
    @Container @ServiceConnection
    static final KafkaContainer broker = new KafkaContainer("apache/kafka-native:3.8.1");

    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired ObjectMapper json;
    @Autowired GearService catalog;

    @Test
    void repeatedConfirmationCountsOnceAndRejectionCountsZero() throws Exception {
        int before = catalog.get(1).availableQuantity();
        var expedition = UUID.randomUUID();
        var order = UUID.randomUUID();
        var item = new RentalItemRequest(1, "Bag", 2, BigDecimal.ONE);
        for (var id : List.of(order, order)) {
            send(expedition, RentalConfirmedEvent.of(UUID.randomUUID(), Instant.now(), "test", expedition,
                    id, BigDecimal.TEN, List.of(item)));
        }
        send(expedition, RentalRejectedEvent.of(UUID.randomUUID(), Instant.now(), "test", expedition, "DECLINED"));
        // Same partition: the final booking proves all earlier records were consumed.
        send(expedition, RentalConfirmedEvent.of(UUID.randomUUID(), Instant.now(), "test", expedition,
                UUID.randomUUID(), BigDecimal.ONE, List.of(new RentalItemRequest(2, "Tent", 1, BigDecimal.ONE))));
        await().atMost(Duration.ofSeconds(60)).untilAsserted(() ->
                assertThat(catalog.get(2).reservedQuantity()).isEqualTo(1));
        assertThat(catalog.get(1).availableQuantity()).isEqualTo(before - 2);
        assertThat(catalog.get(1).reservedQuantity()).isEqualTo(2);
    }

    private void send(UUID key, Object event) throws Exception {
        kafka.send(RentalConfirmedEvent.TOPIC, key.toString(), json.writeValueAsString(event)).get(15, TimeUnit.SECONDS);
    }
}
