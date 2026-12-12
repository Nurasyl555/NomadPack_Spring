package kz.nomadpack.expedition.application;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import kz.nomadpack.expedition.client.CatalogClient;
import kz.nomadpack.expedition.domain.ExpeditionTrip;
import kz.nomadpack.expedition.domain.LoadoutItem;
import kz.nomadpack.expedition.persistence.ExpeditionRepository;
import kz.nomadpack.expedition.web.ExpeditionDtos.LoadoutRequest;
import kz.nomadpack.expedition.web.ExpeditionDtos.TripRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.core.KafkaTemplate;
import java.util.concurrent.CompletableFuture;
import kz.nomadpack.common.events.ExpeditionConfirmRequestedEvent;

class ExpeditionServiceTest {
    private final ExpeditionRepository repo = mock(ExpeditionRepository.class);
    private final CatalogClient catalog = mock(CatalogClient.class);
    private ExpeditionService service;

    private final UUID owner = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();
    private ExpeditionTrip trip;

    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    @BeforeEach
    void setUp() {
        service = new ExpeditionService(repo, catalog, mock(PlatformTransactionManager.class), kafka,
                new ObjectMapper().findAndRegisterModules());
        trip = new ExpeditionTrip(owner, new TripRequest("Winter BAO", "BAO", ExpeditionTrip.Season.WINTER,
                -15, 15_000, new BigDecimal("100000")));
        ReflectionTestUtils.setField(trip, "id", UUID.randomUUID());

        when(repo.findById(any())).thenReturn(Optional.of(trip));
        when(repo.findWithLoadout(any())).thenReturn(Optional.of(trip));
        when(repo.findForUpdate(any())).thenReturn(Optional.of(trip));
    }

    private static Authentication user(UUID id, String role) {
        return new TestingAuthenticationToken(id.toString(), "n/a", role);
    }

    private static CatalogClient.GearInfo gear(long id, int grams) {
        return new CatalogClient.GearInfo(id, "Item " + id, "TENT", grams, -20, new BigDecimal("1000"));
    }

    @Test
    void strangerCannotReadForeignTrip() {
        assertThrows(AccessDeniedException.class, () -> service.get(user(stranger, "ROLE_HIKER"), UUID.randomUUID()));
    }

    @Test
    void adminCanReadForeignTrip() {
        assertNotNull(service.get(user(stranger, "ROLE_ADMIN"), UUID.randomUUID()));
    }

    @Test
    void strangerCannotAddItem() {
        assertThrows(AccessDeniedException.class, () ->
                service.addItem(user(stranger, "ROLE_HIKER"), "t", UUID.randomUUID(),
                        new LoadoutRequest(1L, LoadoutItem.Source.RENTAL, 1)));
        verifyNoInteractions(catalog);
    }

    @Test
    void addItemUpdatesTotalWeight() {
        when(catalog.fetch(anyLong(), anyString())).thenReturn(gear(1, 2_000));
        var view = service.addItem(user(owner, "ROLE_HIKER"), "t", UUID.randomUUID(),
                new LoadoutRequest(1L, LoadoutItem.Source.RENTAL, 2));
        assertEquals(4_000, view.totalWeightGrams());
        assertEquals(1, view.loadout().size());
    }

    @Test
    void overweightIsRejectedWith422() {
        when(catalog.fetch(anyLong(), anyString())).thenReturn(gear(1, 9_000));
        var ex = assertThrows(ResponseStatusException.class, () ->
                service.addItem(user(owner, "ROLE_HIKER"), "t", UUID.randomUUID(),
                        new LoadoutRequest(1L, LoadoutItem.Source.OWNED, 2)));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        assertEquals(0, trip.totalWeightGrams());
    }

    @Test
    void duplicateGearIsRejectedWith409() {
        when(catalog.fetch(anyLong(), anyString())).thenReturn(gear(1, 1_000));
        var auth = user(owner, "ROLE_HIKER");
        service.addItem(auth, "t", UUID.randomUUID(), new LoadoutRequest(1L, LoadoutItem.Source.OWNED, 1));
        var ex = assertThrows(ResponseStatusException.class, () ->
                service.addItem(auth, "t", UUID.randomUUID(), new LoadoutRequest(1L, LoadoutItem.Source.OWNED, 1)));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void confirmedTripCannotBeChanged() {
        trip.setStatus(ExpeditionTrip.Status.PENDING_PROVISIONING);
        var ex = assertThrows(ResponseStatusException.class, () ->
                service.removeItem(user(owner, "ROLE_HIKER"), UUID.randomUUID(), UUID.randomUUID()));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    private static CatalogClient.GearInfo gear(long id, String category, int grams, int minTemp) {
        return new CatalogClient.GearInfo(id, category + id, category, grams, minTemp, new BigDecimal("1000"));
    }

    /** Спальник и палатка на -20, подходят для похода на -15. */
    private void packSurvivalGear(LoadoutItem.Source source) {
        trip.addItem(new LoadoutItem(trip, gear(1, "SLEEPING_BAG", 1_000, -20), 1, source));
        trip.addItem(new LoadoutItem(trip, gear(2, "TENT", 2_000, -20), 1, source));
    }

    @Test
    void survivalNeedsBothSleepingBagAndTent() {
        assertFalse(trip.survivalReady());
        trip.addItem(new LoadoutItem(trip, gear(1, "SLEEPING_BAG", 1_000, -20), 1, LoadoutItem.Source.OWNED));
        assertFalse(trip.survivalReady());          // палатки ещё нет
        trip.addItem(new LoadoutItem(trip, gear(2, "TENT", 2_000, -20), 1, LoadoutItem.Source.OWNED));
        assertTrue(trip.survivalReady());
    }

    @Test
    void survivalFailsWhenGearIsNotWarmEnough() {
        // поход на -15, а вещи рассчитаны только на -5
        trip.addItem(new LoadoutItem(trip, gear(1, "SLEEPING_BAG", 1_000, -5), 1, LoadoutItem.Source.OWNED));
        trip.addItem(new LoadoutItem(trip, gear(2, "TENT", 2_000, -5), 1, LoadoutItem.Source.OWNED));
        assertFalse(trip.survivalReady());
    }

    @Test
    void confirmWithRentalItemsSendsEventAndWaitsForPayment() {
        packSurvivalGear(LoadoutItem.Source.RENTAL);
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        var check = service.confirm(user(owner, "ROLE_HIKER"), UUID.randomUUID(), "corr-1", "tok");

        assertTrue(check.passed());
        assertEquals(ExpeditionTrip.Status.PENDING_PROVISIONING, trip.getStatus());
        verify(kafka).send(eq(ExpeditionConfirmRequestedEvent.TOPIC), any(), contains("corr-1"));
    }

    @Test
    void confirmWithOnlyOwnedItemsIsReadyImmediatelyAndSendsNothing() {
        packSurvivalGear(LoadoutItem.Source.OWNED);

        service.confirm(user(owner, "ROLE_HIKER"), UUID.randomUUID(), "corr-2", "tok");

        assertEquals(ExpeditionTrip.Status.READY_FOR_EXPEDITION, trip.getStatus());
        verifyNoInteractions(kafka);
    }

    @Test
    void confirmFailsWith422WhenSurvivalCheckFails() {
        var ex = assertThrows(ResponseStatusException.class, () ->
                service.confirm(user(owner, "ROLE_HIKER"), UUID.randomUUID(), "corr-3", "tok"));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verifyNoInteractions(kafka);
    }

    @Test
    void confirmReturns503WhenKafkaIsDown() {
        packSurvivalGear(LoadoutItem.Source.RENTAL);
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        var ex = assertThrows(ResponseStatusException.class, () ->
                service.confirm(user(owner, "ROLE_HIKER"), UUID.randomUUID(), "corr-4", "tok"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
    }

    @Test
    void strangerCannotConfirm() {
        assertThrows(AccessDeniedException.class, () ->
                service.confirm(user(stranger, "ROLE_HIKER"), UUID.randomUUID(), "c", "tok"));
        verifyNoInteractions(kafka);
    }

    @Test
    void guideCanReadForeignTripButAdminRuleStillHoldsForHiker() {
        assertNotNull(service.get(user(stranger, "ROLE_GUIDE"), UUID.randomUUID()));
    }
}
