package kz.nomadpack.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kz.nomadpack.common.security.Ownership;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping({"/api/users", "/api/v1/users"})
class UserController {
    enum Role { ROLE_HIKER, ROLE_GUIDE, ROLE_ADMIN }
    record Profile(UUID id, String email, String displayName, String role, Instant createdAt) {}
    record UpdateProfile(@Size(max = 100) String displayName) {}
    record ChangeRole(@NotNull Role role) {}
    record PageInfo(int number, int size, long totalElements) {}
    record UserPage(List<Profile> content, PageInfo page) {}

    private static final String COLUMNS = "SELECT id, email, display_name, role, created_at FROM account";
    private static final RowMapper<Profile> PROFILE = (rs, i) -> new Profile(rs.getObject("id", UUID.class),
            rs.getString("email"), rs.getString("display_name"), rs.getString("role"),
            rs.getTimestamp("created_at").toInstant());

    private final JdbcTemplate db;

    UserController(JdbcTemplate db) {
        this.db = db;
    }

    private Profile find(UUID id) {
        var found = db.query(COLUMNS + " WHERE id = ?", PROFILE, id);
        if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        return found.get(0);
    }

    @GetMapping("/me")
    Profile me(Authentication auth) {
        try {
            return find(Ownership.userId(auth));
        } catch (ResponseStatusException e) {
            // токен валиден, но аккаунта уже нет
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists");
        }
    }

    @PutMapping("/me")
    Profile updateMe(Authentication auth, @Valid @RequestBody UpdateProfile input) {
        UUID id = Ownership.userId(auth);
        String name = input.displayName() == null || input.displayName().isBlank() ? null : input.displayName().trim();
        if (db.update("UPDATE account SET display_name = ? WHERE id = ?", name, id) == 0)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists");
        return find(id);
    }

    /** Ownership: свой профиль или ADMIN, чужой профиль даёт 403. */
    @GetMapping("/{id}")
    Profile byId(Authentication auth, @PathVariable("id") UUID id) {
        Ownership.requireOwnerOrAdmin(auth, id);
        return find(id);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    UserPage list(@RequestParam(name = "page", defaultValue = "0") int page,
                  @RequestParam(name = "size", defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be >= 0 and size 1..100");
        long total = db.queryForObject("SELECT count(*) FROM account", Long.class);
        var content = db.query(COLUMNS + " ORDER BY created_at, id LIMIT ? OFFSET ?", PROFILE, size, (long) page * size);
        return new UserPage(content, new PageInfo(page, size, total));
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    Profile changeRole(Authentication auth, @PathVariable("id") UUID id, @Valid @RequestBody ChangeRole input) {
        if (Ownership.userId(auth).equals(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Administrators cannot change their own role");
        if (db.update("UPDATE account SET role = ? WHERE id = ?", input.role().name(), id) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        return find(id);
    }
}
