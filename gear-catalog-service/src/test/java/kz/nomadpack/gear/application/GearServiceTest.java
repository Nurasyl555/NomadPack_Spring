package kz.nomadpack.gear.application;

import kz.nomadpack.gear.domain.GearDetails;
import kz.nomadpack.gear.domain.GearEntity;
import kz.nomadpack.gear.persistence.GearRepository;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GearServiceTest {
    private final GearRepository catalog = mock(GearRepository.class);
    private final GearService service = new GearService(catalog);

    @Test
    void createStoresNormalizedNameAndReturnsAssignedId() {
        when(catalog.save(any(GearEntity.class))).thenAnswer(invocation -> {
            GearEntity entity = invocation.getArgument(0);
            ReflectionTestUtils.setField(entity, "id", 42L);
            return entity;
        });
        var details = new GearDetails("  Палатка  ", "TENT", 2200, -10, BigDecimal.TEN,
                GearDetails.Season.WINTER, GearDetails.WaterproofRating.WATERPROOF, BigDecimal.ONE, 0);
        var item = service.create(details);
        assertThat(item.id()).isEqualTo(42);
        assertThat(item.details().name()).isEqualTo("Палатка");
        assertThat(item.details().weightGrams()).isEqualTo(2200);
    }

    @Test
    void missingGearReturnsNotFound() {
        when(catalog.findById(42L)).thenReturn(Optional.empty());
        assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.get(42))
                .extracting(ResponseStatusException::getStatusCode).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
