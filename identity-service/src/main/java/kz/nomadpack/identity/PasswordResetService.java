package kz.nomadpack.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class PasswordResetService {
    static final Duration TOKEN_LIFETIME = Duration.ofMinutes(30);
    /** Не чаще одного письма в минуту на аккаунт (защита от спама на чужой email). */
    static final Duration MIN_INTERVAL = Duration.ofSeconds(60);
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final AccountRepository accounts;
    private final PasswordResetRepository resets;
    private final PasswordResetNotifier notifier;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    PasswordResetService(AccountRepository accounts, PasswordResetRepository resets, PasswordResetNotifier notifier,
                         PasswordEncoder passwords, Clock clock) {
        this.accounts = accounts;
        this.resets = resets;
        this.notifier = notifier;
        this.passwords = passwords;
        this.clock = clock;
    }

    /**
     * Ничего не сообщает о том, существует ли аккаунт: для неизвестного email, для чрезмерно частых запросов
     * и для сбоя отправки ответ одинаковый (контроллер всегда отвечает 202).
     */
    @Transactional
    void requestReset(String email) {
        String normalized = PasswordPolicy.email(email);
        Instant now = clock.instant();
        var accountId = accounts.findIdByEmail(normalized);
        if (accountId.isEmpty()) return;

        var last = resets.latestCreatedAt(accountId.get());
        if (last.isPresent() && last.get().plus(MIN_INTERVAL).isAfter(now)) return;

        resets.deleteExpired(now);
        resets.deleteForAccount(accountId.get());
        String token = newToken();
        resets.insert(UUID.randomUUID(), accountId.get(), hash(token), now, now.plus(TOKEN_LIFETIME));
        try {
            notifier.send(normalized, token);
        } catch (RuntimeException e) {
            log.error("Could not deliver password reset to account {}", accountId.get(), e);
        }
    }

    @Transactional
    void reset(String token, String newPassword) {
        PasswordPolicy.password(newPassword); // до проверки токена: слабый пароль не сжигает токен
        if (token == null || token.isBlank() || token.length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired token");
        }
        UUID accountId = resets.consume(hash(token.trim()), clock.instant())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired token"));
        accounts.updatePassword(accountId, passwords.encode(newPassword));
        resets.deleteForAccount(accountId); // остальные выданные токены этого аккаунта больше не действуют
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
