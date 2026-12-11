package kz.nomadpack.identity;

import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Первый администратор для демо. Работает только если заданы BOOTSTRAP_ADMIN_EMAIL и
 * BOOTSTRAP_ADMIN_PASSWORD (>= 8 символов). Существующий аккаунт не трогает.
 */
@Component
class AdminBootstrap implements ApplicationRunner {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;

    AdminBootstrap(JdbcTemplate db, PasswordEncoder encoder,
                   @Value("${nomadpack.bootstrap-admin.email:}") String email,
                   @Value("${nomadpack.bootstrap-admin.password:}") String password) {
        this.db = db;
        this.encoder = encoder;
        this.email = email.trim().toLowerCase(Locale.ROOT);
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isEmpty() && password.isEmpty()) return;
        if (!email.matches("[^@ ]+@[^@ ]+") || password.length() < 8)
            throw new IllegalStateException("BOOTSTRAP_ADMIN_EMAIL must be an email and BOOTSTRAP_ADMIN_PASSWORD at least 8 characters");
        db.update("""
                INSERT INTO account (id, email, password_hash, role) VALUES (?, ?, ?, 'ROLE_ADMIN')
                ON CONFLICT (email) DO NOTHING
                """, UUID.randomUUID(), email, encoder.encode(password));
    }
}
