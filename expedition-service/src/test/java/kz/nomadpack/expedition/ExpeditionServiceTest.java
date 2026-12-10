package kz.nomadpack.expedition;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import kz.nomadpack.expedition.ExpeditionDtos.LoadoutRequest;
import kz.nomadpack.expedition.ExpeditionDtos.TripRequest;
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

class ExpeditionServiceTest {
    private final ExpeditionRepository repo = mock(ExpeditionRepository.class);
    private final CatalogClient catalog = mock(CatalogClient.class);
    private ExpeditionService service;

    private final UUID owner = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();
    private ExpeditionTrip trip;


    @BeforeEach
    void setUp() {
        service = new ExpeditionService(repo, catalog, mock(PlatformTransactionManager.class), mock(KafkaTemplate.class),
                new ObjectMapper());
        trip = new ExpeditionTrip(owner, new TripRequest("Winter BAO", "BAO", ExpeditionTrip.Season.WINTER,
                -15, 15_000, new BigDecimal("100000")));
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
}
