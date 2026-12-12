package kz.nomadpack.gear.application;

import kz.nomadpack.gear.persistence.GearRepository;
import kz.nomadpack.gear.persistence.WardrobeRepository;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class WardrobeServiceTest {
    private final GearRepository catalog = mock(GearRepository.class);
    private final WardrobeRepository wardrobe = mock(WardrobeRepository.class);
    private final WardrobeService service = new WardrobeService(wardrobe, catalog);
    private final UUID owner = UUID.randomUUID();

    @Test
    void unknownGearCannotBeAdded() {
        assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.add(owner, 42))
                .extracting(ResponseStatusException::getStatusCode).isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(wardrobe);
    }

    @Test
    void ownerCanRemoveEntry() {
        when(wardrobe.deleteOwned(7, owner)).thenReturn(1);
        service.remove(owner, 7);
        verify(wardrobe).deleteOwned(7, owner);
        verifyNoMoreInteractions(wardrobe);
    }

    @Test
    void existingEntryOfAnotherOwnerIsForbidden() {
        when(wardrobe.existsById(7L)).thenReturn(true);
        assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.remove(owner, 7))
                .extracting(ResponseStatusException::getStatusCode).isEqualTo(HttpStatus.FORBIDDEN);
        verify(wardrobe).deleteOwned(7, owner);
    }

    @Test
    void missingEntryReturnsNotFound() {
        assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.remove(owner, 7))
                .extracting(ResponseStatusException::getStatusCode).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
