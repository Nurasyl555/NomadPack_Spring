package kz.nomadpack.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    private static final String PASSWORD = "Password123!";

    @Mock AccountRepository accounts;
    @Mock JwtEncoder tokens;
    final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(accounts, tokens, encoder, 60);
    }

    private static HttpStatus statusOf(ResponseStatusException e) {
        return HttpStatus.valueOf(e.getStatusCode().value());
    }

    @Test
    void registerNormalizesEmailAndStoresOnlyBcryptHash() {
        UUID id = service.register("  User@Example.KZ ", PASSWORD);

        var hash = ArgumentCaptor.forClass(String.class);
        verify(accounts).insert(eq(id), eq("user@example.kz"), hash.capture());
        assertThat(hash.getValue()).isNotEqualTo(PASSWORD).startsWith("$2");
        assertTrue(encoder.matches(PASSWORD, hash.getValue()));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "no-at-sign", "a b@c.d", "x@", "@y"})
    void invalidEmailIs400(String email) {
        var e = assertThrows(ResponseStatusException.class, () -> service.register(email, PASSWORD));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(e));
        verifyNoInteractions(accounts);
    }

    @Test
    void shortOrTooLongPasswordIs400() {
        assertEquals(HttpStatus.BAD_REQUEST,
                statusOf(assertThrows(ResponseStatusException.class, () -> service.register("a@b.kz", "short"))));
        assertEquals(HttpStatus.BAD_REQUEST,
                statusOf(assertThrows(ResponseStatusException.class, () -> service.register("a@b.kz", "x".repeat(73)))));
        verifyNoInteractions(accounts);
    }

    @Test
    void duplicateEmailIs409() {
        doThrow(new DuplicateKeyException("duplicate")).when(accounts).insert(any(), any(), any());
        var e = assertThrows(ResponseStatusException.class, () -> service.register("a@b.kz", PASSWORD));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    @Test
    void loginIssuesTokenWithSubjectRoleAndLifetime() {
        UUID id = UUID.randomUUID();
        when(accounts.findByEmail("a@b.kz"))
                .thenReturn(Optional.of(new AccountRepository.Account(id, encoder.encode(PASSWORD), "ROLE_GUIDE")));
        when(tokens.encode(any(JwtEncoderParameters.class))).thenReturn(
                Jwt.withTokenValue("signed-token").header("alg", "HS256").claim("sub", id.toString()).build());

        assertEquals("signed-token", service.login("A@B.kz", PASSWORD));

        var captor = ArgumentCaptor.forClass(JwtEncoderParameters.class);
        verify(tokens).encode(captor.capture());
        var claims = captor.getValue().getClaims();
        assertEquals(id.toString(), claims.getSubject());
        assertEquals("nomadpack", claims.getClaimAsString("iss"));
        assertEquals(java.util.List.of("ROLE_GUIDE"), claims.getClaimAsStringList("roles"));
        assertEquals(60, Duration.between(claims.getIssuedAt(), claims.getExpiresAt()).toMinutes());
    }

    @Test
    void wrongPasswordIs401AndNoTokenIssued() {
        when(accounts.findByEmail("a@b.kz")).thenReturn(Optional.of(
                new AccountRepository.Account(UUID.randomUUID(), encoder.encode(PASSWORD), "ROLE_HIKER")));
        var e = assertThrows(ResponseStatusException.class, () -> service.login("a@b.kz", "Wrong-password-1"));
        assertEquals(HttpStatus.UNAUTHORIZED, statusOf(e));
        verifyNoInteractions(tokens);
    }

    @Test
    void unknownEmailGivesSame401AsWrongPassword() {
        when(accounts.findByEmail("ghost@b.kz")).thenReturn(Optional.empty());
        var e = assertThrows(ResponseStatusException.class, () -> service.login("ghost@b.kz", PASSWORD));
        assertEquals(HttpStatus.UNAUTHORIZED, statusOf(e));
        verifyNoInteractions(tokens);
    }

    @Test
    void nonPositiveLifetimeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AuthService(accounts, tokens, encoder, 0));
    }
}
