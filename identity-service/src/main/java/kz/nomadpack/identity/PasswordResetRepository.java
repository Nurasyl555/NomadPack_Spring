package kz.nomadpack.identity;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class PasswordResetRepository {
    private final JdbcTemplate db;

    PasswordResetRepository(JdbcTemplate db) {
        this.db = db;
    }

    Optional<Instant> latestCreatedAt(UUID accountId) {
        Timestamp latest = db.queryForObject(
                "SELECT max(created_at) FROM password_reset_token WHERE account_id = ?", Timestamp.class, accountId);
        return Optional.ofNullable(latest).map(Timestamp::toInstant);
    }

    void insert(UUID id, UUID accountId, String tokenHash, Instant createdAt, Instant expiresAt) {
        db.update("INSERT INTO password_reset_token (id, account_id, token_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
                id, accountId, tokenHash, Timestamp.from(createdAt), Timestamp.from(expiresAt));
    }

    void deleteForAccount(UUID accountId) {
        db.update("DELETE FROM password_reset_token WHERE account_id = ?", accountId);
    }

    void deleteExpired(Instant now) {
        db.update("DELETE FROM password_reset_token WHERE expires_at <= ?", Timestamp.from(now));
    }

    /** Атомарно удаляет действующий токен и возвращает его аккаунт: повторно использовать токен нельзя. */
    Optional<UUID> consume(String tokenHash, Instant now) {
        return db.query("DELETE FROM password_reset_token WHERE token_hash = ? AND expires_at > ? RETURNING account_id",
                (rs, i) -> rs.getObject(1, UUID.class), tokenHash, Timestamp.from(now)).stream().findFirst();
    }
}
