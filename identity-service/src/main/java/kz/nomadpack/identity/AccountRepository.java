package kz.nomadpack.identity;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class AccountRepository {
    record Account(UUID id, String hash, String role) {}

    private final JdbcTemplate db;

    AccountRepository(JdbcTemplate db) {
        this.db = db;
    }

    /** @throws org.springframework.dao.DuplicateKeyException если email уже занят */
    void insert(UUID id, String email, String passwordHash) {
        db.update("INSERT INTO account (id, email, password_hash) VALUES (?, ?, ?)", id, email, passwordHash);
    }

    Optional<Account> findByEmail(String email) {
        return db.query("SELECT id, password_hash, role FROM account WHERE email = ?",
                (rs, i) -> new Account(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)), email)
                .stream().findFirst();
    }

    Optional<UUID> findIdByEmail(String email) {
        return db.query("SELECT id FROM account WHERE email = ?", (rs, i) -> rs.getObject(1, UUID.class), email)
                .stream().findFirst();
    }

    void updatePassword(UUID id, String passwordHash) {
        db.update("UPDATE account SET password_hash = ? WHERE id = ?", passwordHash, id);
    }
}
