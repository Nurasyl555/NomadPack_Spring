package kz.nomadpack.common.security;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

class OwnershipTest {
    private Authentication user(UUID id, String role) {
        return new TestingAuthenticationToken(id.toString(), null, role);
    }

    @Test
    void ownerPasses() {
        UUID id = UUID.randomUUID();
        assertDoesNotThrow(() -> Ownership.requireOwnerOrAdmin(user(id, "ROLE_HIKER"), id));
    }

    @Test
    void strangerGets403() {
        assertThrows(AccessDeniedException.class,
                () -> Ownership.requireOwnerOrAdmin(user(UUID.randomUUID(), "ROLE_HIKER"), UUID.randomUUID()));
    }

    @Test
    void guideIsNotAdmin() {
        assertFalse(Ownership.isOwnerOrAdmin(user(UUID.randomUUID(), "ROLE_GUIDE"), UUID.randomUUID()));
    }

    @Test
    void adminPassesForAnyOwner() {
        assertTrue(Ownership.isOwnerOrAdmin(user(UUID.randomUUID(), "ROLE_ADMIN"), UUID.randomUUID()));
    }
}
