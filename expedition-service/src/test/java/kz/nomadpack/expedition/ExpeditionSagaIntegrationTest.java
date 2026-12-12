package kz.nomadpack.expedition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import kz.nomadpack.common.events.RentalConfirmedEvent;
import kz.nomadpack.common.events.RentalRejectedEvent;
import kz.nomadpack.expedition.application.ExpeditionService;
import kz.nomadpack.expedition.client.CatalogClient;
import kz.nomadpack.expedition.domain.ExpeditionTrip;
import kz.nomadpack.expedition.domain.LoadoutItem;
import kz.nomadpack.expedition.persistence.ExpeditionRepository;
import kz.nomadpack.expedition.web.ExpeditionDtos.TripRequest;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest(properties = {
        "JWT_SECRET=integration-test-only-32-character-secret",
        "nomadpack.kafka.retry-backoff-ms=100"})
@Testcontainers(disabledWithoutDocker = true)
class ExpeditionSagaIntegrationTest {

    @Container @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");
    @Container @ServiceConnection
    static final KafkaContainer broker = new KafkaContainer("apache/kafka-native:3.8.1");

    @Autowired
    ExpeditionService service;
    @Autowired
    ExpeditionRepository repo;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired ObjectMapper json;
    @MockitoBean
    CatalogClient catalog;   // каталог в этом тесте не нужен

    private final UUID owner = UUID.randomUUID();
    private final TestingAuthenticationToken hiker =
            new TestingAuthenticationToken(owner.toString(), "n/a", "ROLE_HIKER");

    private UUID savedTrip(LoadoutItem.Source source) {
        var trip = new ExpeditionTrip(owner, new TripRequest("Test", "BAO", ExpeditionTrip.Season.WINTER,
                -10, 15_000, new BigDecimal("50000")));
        trip.addItem(new LoadoutItem(trip,
                new CatalogClient.GearInfo(1, "Bag", "SLEEPING_BAG", 1_250, -15, new BigDecimal("2400")), 1, source));
        trip.addItem(new LoadoutItem(trip,
                new CatalogClient.GearInfo(2, "Tent", "TENT", 2_350, -25, new BigDecimal("4100")), 1, source));
        return repo.save(trip).getId();
    }

    private ExpeditionTrip.Status statusOf(UUID id) {
        return repo.findById(id).orElseThrow().getStatus();
    }

    private void send(UUID key, String payload) throws Exception {
        kafka.send(RentalConfirmedEvent.TOPIC, key.toString(), payload).get(15, TimeUnit.SECONDS);
    }

    @Test
    void ownedOnlyTripIsReadyWithoutWaitingForRental() {
        UUID id = savedTrip(LoadoutItem.Source.OWNED);
        service.confirm(hiker, id, "corr", "tok");
        assertThat(statusOf(id)).isEqualTo(ExpeditionTrip.Status.READY_FOR_EXPEDITION);
    }

    @Test
    void successfulRentalMakesTripReady() throws Exception {
        UUID id = savedTrip(LoadoutItem.Source.RENTAL);
        service.confirm(hiker, id, "corr", "tok");
        assertThat(statusOf(id)).isEqualTo(ExpeditionTrip.Status.PENDING_PROVISIONING);

        send(id, json.writeValueAsString(RentalConfirmedEvent.of(UUID.randomUUID(), Instant.now(), "corr",
                id, UUID.randomUUID(), BigDecimal.TEN, List.of())));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(statusOf(id)).isEqualTo(ExpeditionTrip.Status.READY_FOR_EXPEDITION));
    }

    @Test
    void rejectedPaymentCompensatesToPackingFailed() throws Exception {
        UUID id = savedTrip(LoadoutItem.Source.RENTAL);
        service.confirm(hiker, id, "corr", "tok");

        send(id, json.writeValueAsString(RentalRejectedEvent.of(UUID.randomUUID(), Instant.now(), "corr",
                id, "INSUFFICIENT_BUDGET")));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(statusOf(id)).isEqualTo(ExpeditionTrip.Status.PACKING_FAILED));
    }

    @Test
    void cancelledRentalTakesReadyTripOutOfReady() throws Exception {
        UUID id = savedTrip(LoadoutItem.Source.RENTAL);
        service.confirm(hiker, id, "corr", "tok");
        send(id, json.writeValueAsString(RentalConfirmedEvent.of(UUID.randomUUID(), Instant.now(), "corr",
                id, UUID.randomUUID(), BigDecimal.TEN, List.of())));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(statusOf(id)).isEqualTo(ExpeditionTrip.Status.READY_FOR_EXPEDITION));

        send(id, json.writeValueAsString(RentalRejectedEvent.of(UUID.randomUUID(), Instant.now(), "corr",
                id, "CANCELLED_BY_OWNER")));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(statusOf(id)).isEqualTo(ExpeditionTrip.Status.CANCELLED));
    }

    @Test
    void brokenMessageEndsUpInDeadLetterTopic() throws Exception {
        send(UUID.randomUUID(), "{broken-json");

        var props = Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "dlt-checker",
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (var consumer = new DefaultKafkaConsumerFactory<>(props,
                new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            consumer.subscribe(List.of(RentalConfirmedEvent.TOPIC + ".DLT"));
            var record = KafkaTestUtils.getSingleRecord(consumer,
                    RentalConfirmedEvent.TOPIC + ".DLT", Duration.ofSeconds(30));
            assertThat(record.value()).isEqualTo("{broken-json");
        }
    }

    @Test
    void staleVersionIsRejectedByOptimisticLock() {
        UUID id = savedTrip(LoadoutItem.Source.OWNED);
        var stale = repo.findById(id).orElseThrow();      // версия 0, объект отсоединён
        var fresh = repo.findById(id).orElseThrow();
        fresh.toggleFavorite();
        repo.save(fresh);                                   // версия стала 1

        stale.toggleFavorite();
        assertThatThrownBy(() -> repo.save(stale))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}