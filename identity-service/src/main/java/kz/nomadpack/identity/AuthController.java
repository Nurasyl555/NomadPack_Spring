package kz.nomadpack.identity;

import java.time.Instant;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping({"/api/auth", "/api/v1/auth"})
class AuthController {
    record Credentials(String email, String password) {}
    record Account(UUID id, String hash, String role) {}
    private final JdbcTemplate db;
    private final JwtEncoder tokens;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();

    private final Duration tokenLifetime;

    AuthController(JdbcTemplate db, SecretKeySpec key,
                   @Value("${nomadpack.jwt.expiration-minutes}") int expirationMinutes) {
        if (expirationMinutes < 1) throw new IllegalArgumentException("JWT_EXPIRATION_MINUTES must be positive");
        this.tokenLifetime = Duration.ofMinutes(expirationMinutes);
        this.db = db;
        this.tokens = new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    private String email(Credentials input) {
        if (input.email() == null || !input.email().matches("[^@ ]+@[^@ ]+")
                || input.password() == null || input.password().length() < 8
                || input.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return input.email().trim().toLowerCase(Locale.ROOT);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> register(@RequestBody Credentials input) {
        UUID id = UUID.randomUUID();
        try {
            db.update("INSERT INTO account (id, email, password_hash) VALUES (?, ?, ?)", id, email(input), passwords.encode(input.password()));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        return Map.of("id", id);
    }

    @PostMapping("/login")
    Map<String, String> login(@RequestBody Credentials input) {
        var accounts = db.query("SELECT id,password_hash,role FROM account WHERE email=?",
                (rs, i) -> new Account(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)), email(input));
        if (accounts.isEmpty() || !passwords.matches(input.password(), accounts.get(0).hash()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("nomadpack").subject(accounts.get(0).id().toString())
                .issuedAt(now).expiresAt(now.plus(tokenLifetime)).claim("roles", List.of(accounts.get(0).role())).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return Map.of("accessToken", tokens.encode(JwtEncoderParameters.from(header, claims)).getTokenValue());
    }
}
