package kz.nomadpack.common.security;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

/**
 * Помощники для проверки владельца ресурса. Работают с любым Authentication, где name = sub токена
 * (для JwtAuthenticationToken это userId). Чужой ресурс: AccessDeniedException, то есть 403.
 */
public final class Ownership {
    private Ownership() {}

    public static UUID userId(Authentication auth) {
        return UUID.fromString(auth.getName());
    }

    public static boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    public static boolean isOwnerOrAdmin(Authentication auth, UUID ownerId) {
        return isAdmin(auth) || userId(auth).equals(ownerId);
    }

    public static void requireOwnerOrAdmin(Authentication auth, UUID ownerId) {
        if (!isOwnerOrAdmin(auth, ownerId)) {
            throw new AccessDeniedException("Resource belongs to another user");
        }
    }
}
