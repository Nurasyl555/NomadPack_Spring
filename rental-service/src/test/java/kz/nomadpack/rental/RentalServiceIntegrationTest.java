package kz.nomadpack.rental;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import kz.nomadpack.common.events.ExpeditionConfirmRequestedEvent;
import kz.nomadpack.common.events.RentalConfirmedEvent;
import kz.nomadpack.common.events.RentalItemRequest;
import kz.nomadpack.common.events.RentalRejectedEvent;
import kz.nomadpack.rental.domain.RentalStatus;
import kz.nomadpack.rental.persistence.RentalOrderRepository;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = "JWT_SECRET=test-secret-test-secret-test-secret-123")
class RentalServiceIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection
    static final KafkaContainer kafka = new KafkaContainer("apache/kafka-native:3.8.1");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private RentalOrderRepository repository;
    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    void processesConfirmedRejectedAndMalformedKafkaEventsEndToEnd() throws Exception {
        // Seed migration V3 populated 3 orders
        assertThat(repository.count()).isGreaterThanOrEqualTo(3);

        try (Consumer<String, String> resultsConsumer = createConsumer("it-results-group", RentalConfirmedEvent.TOPIC);
             Consumer<String, String> dltConsumer = createConsumer("it-dlt-group", ExpeditionConfirmRequestedEvent.TOPIC + ".DLT")) {

            // 1. Success path
            UUID expOk = UUID.randomUUID();
            UUID hiker = UUID.randomUUID();
            var okEvent = new ExpeditionConfirmRequestedEvent(
                    UUID.randomUUID(), Instant.now(), "corr-it-ok", expOk, hiker,
                    new BigDecimal("20000.00"), "tok_visa_ok",
                    List.of(new RentalItemRequest(1L, "Зимний спальник", 2, new BigDecimal("4200.00")))
            );
            kafkaTemplate.send(ExpeditionConfirmRequestedEvent.TOPIC, expOk.toString(), json.writeValueAsString(okEvent))
                    .get(10, TimeUnit.SECONDS);

            ConsumerRecord<String, String> okRecord = waitForRecord(resultsConsumer, expOk.toString());
            JsonNode okNode = json.readTree(okRecord.value());
            assertThat(okNode.get("eventType").asText()).isEqualTo(RentalConfirmedEvent.EVENT_TYPE);
            // Kafka can deliver the result before the listener's database transaction commits.
            await().atMost(10, TimeUnit.SECONDS).untilAsserted(() ->
                    assertThat(repository.findWithLinesByExpeditionId(expOk))
                            .isPresent()
                            .get()
                            .extracting(o -> o.getStatus())
                            .isEqualTo(RentalStatus.CONFIRMED));
            assertThat(meterRegistry.get("nomadpack.rentals.confirmed").counter().count()).isGreaterThanOrEqualTo(1.0);

            // Verify REST API, ownership, and X-Correlation-Id propagation via MockMvc
            mvc.perform(get("/api/v1/rentals/by-expedition/" + expOk)
                            .header("X-Correlation-Id", "it-corr-get-01")
                            .with(jwt().jwt(j -> j.subject(hiker.toString()))
                                    .authorities(new SimpleGrantedAuthority("ROLE_HIKER"))))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Correlation-Id", "it-corr-get-01"))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.lines[0].gearName").value("Зимний спальник"));

            // 1b. Cancel confirmed order via REST and verify Kafka rejection + metric
            String orderId = repository.findWithLinesByExpeditionId(expOk).orElseThrow().getId().toString();
            mvc.perform(post("/api/v1/rentals/" + orderId + "/cancel")
                            .header("X-Correlation-Id", "it-corr-cancel-01")
                            .with(jwt().jwt(j -> j.subject(hiker.toString()))
                                    .authorities(new SimpleGrantedAuthority("ROLE_HIKER"))))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Correlation-Id", "it-corr-cancel-01"))
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.rejectionReason").value("CANCELLED_BY_OWNER"));

            ConsumerRecord<String, String> cancelRecord = waitForRecord(resultsConsumer, expOk.toString());
            assertThat(json.readTree(cancelRecord.value()).get("reason").asText()).isEqualTo("CANCELLED_BY_OWNER");

            // 2. Failure / compensation trigger path
            UUID expFail = UUID.randomUUID();
            var failEvent = new ExpeditionConfirmRequestedEvent(
                    UUID.randomUUID(), Instant.now(), "corr-it-fail", expFail, hiker,
                    new BigDecimal("20000.00"), "DECLINE_TEST",
                    List.of(new RentalItemRequest(2L, "Палатка", 1, new BigDecimal("5800.00")))
            );
            kafkaTemplate.send(ExpeditionConfirmRequestedEvent.TOPIC, expFail.toString(), json.writeValueAsString(failEvent))
                    .get(10, TimeUnit.SECONDS);

            ConsumerRecord<String, String> failRecord = waitForRecord(resultsConsumer, expFail.toString());
            JsonNode failNode = json.readTree(failRecord.value());
            assertThat(failNode.get("eventType").asText()).isEqualTo(RentalRejectedEvent.EVENT_TYPE);
            assertThat(failNode.get("reason").asText()).isEqualTo("PAYMENT_DECLINED");

            // 3. Malformed payload -> Dead-Letter Topic
            String badKey = "bad-" + UUID.randomUUID();
            kafkaTemplate.send(ExpeditionConfirmRequestedEvent.TOPIC, badKey, "{not-valid-json")
                    .get(10, TimeUnit.SECONDS);

            ConsumerRecord<String, String> dltRecord = waitForRecord(dltConsumer, badKey);
            assertThat(dltRecord.value()).isEqualTo("{not-valid-json");

            // 4. Actuator probes (with DB) and Prometheus business metrics
            mvc.perform(get("/actuator/health/liveness"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"));

            mvc.perform(get("/actuator/health/readiness"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.components.db.status").value("UP"));

            mvc.perform(get("/actuator/prometheus"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("nomadpack_rentals_confirmed_total")))
                    .andExpect(content().string(containsString("nomadpack_rentals_rejected_total")))
                    .andExpect(content().string(containsString("nomadpack_rentals_cancelled_total")));
        }
    }

    private Consumer<String, String> createConsumer(String groupId, String topic) {
        Map<String, Object> props = KafkaTestUtils.consumerProps(kafka.getBootstrapServers(), groupId, "true");
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(
                props, new StringDeserializer(), new StringDeserializer()).createConsumer();
        consumer.subscribe(List.of(topic));
        return consumer;
    }

    private static ConsumerRecord<String, String> waitForRecord(Consumer<String, String> consumer, String expectedKey) {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(300))) {
                if (expectedKey.equals(record.key())) {
                    return record;
                }
            }
        }
        throw new AssertionError("Timed out waiting for Kafka record with key=" + expectedKey);
    }
}
