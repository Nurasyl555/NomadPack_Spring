package kz.nomadpack.identity;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class AuthService {
    static final String ISSUER = "nomadpack";

    private final AccountRepository accounts;
    private final JwtEncoder tokens;
    private final PasswordEncoder passwords;
    private final Duration tokenLifetime;
    /** Хеш-заглушка: для неизвестного email тоже выполняется BCrypt, чтобы время ответа не выдавало, есть ли аккаунт. */
    private final String timingEqualizer;

    AuthService(AccountRepository accounts, JwtEncoder tokens, PasswordEncoder passwords,
                @Value("${nomadpack.jwt.expiration-minutes}") int expirationMinutes) {
        if (expirationMinutes < 1) throw new IllegalArgumentException("JWT_EXPIRATION_MINUTES must be positive");
        this.accounts = accounts;
        this.tokens = tokens;
        this.passwords = passwords;
        this.tokenLifetime = Duration.ofMinutes(expirationMinutes);
        this.timingEqualizer = passwords.encode("timing-equalizer");
    }

    /** Возвращает приведённый к нижнему регистру email или бросает 400. */
    private String validate(String email, String password) {
        String normalized = email == null ? "" : email.trim();
        if (!normalized.matches("[^@ ]+@[^@ ]+")
                || password == null || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return normalized.toLowerCase(Locale.ROOT);
    }

    UUID register(String email, String password) {
        String normalized = validate(email, password);
        UUID id = UUID.randomUUID();
        try {
            accounts.insert(id, normalized, passwords.encode(password));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        return id;
    }

    String login(String email, String password) {
        var found = accounts.findByEmail(validate(email, password));
        boolean matches = passwords.matches(password, found.map(AccountRepository.Account::hash).orElse(timingEqualizer));
        if (found.isEmpty() || !matches) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);

        var account = found.get();
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(ISSUER).subject(account.id().toString())
                .issuedAt(now).expiresAt(now.plus(tokenLifetime)).claim("roles", List.of(account.role())).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return tokens.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
