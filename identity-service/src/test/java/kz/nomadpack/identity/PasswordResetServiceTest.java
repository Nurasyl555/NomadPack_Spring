package kz.nomadpack.identity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final UUID ACCOUNT = UUID.randomUUID();

    @Mock AccountRepository accounts;
    @Mock PasswordResetRepository resets;
    @Mock PasswordResetNotifier notifier;
    final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    PasswordResetService service;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(accounts, resets, notifier, encoder, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void knownAccount() {
        when(accounts.findIdByEmail("a@b.kz")).thenReturn(Optional.of(ACCOUNT));
    }

    @Test
    void unknownEmailDoesNothingAndDoesNotFail() {
        when(accounts.findIdByEmail("ghost@b.kz")).thenReturn(Optional.empty());
        assertDoesNotThrow(() -> service.requestReset("  Ghost@B.kz "));
        verifyNoInteractions(resets, notifier);
    }

    @Test
    void malformedEmailIs400() {
        var e = assertThrows(ResponseStatusException.class, () -> service.requestReset("not-an-email"));
        assertEquals(400, e.getStatusCode().value());
        verifyNoInteractions(accounts, resets, notifier);
    }

    @Test
    void storesOnlyHashAndSendsRawToken() {
        knownAccount();
        when(resets.latestCreatedAt(ACCOUNT)).thenReturn(Optional.empty());

        service.requestReset("A@B.kz");

        var storedHash = ArgumentCaptor.forClass(String.class);
        verify(resets).insert(any(UUID.class), eq(ACCOUNT), storedHash.capture(), eq(NOW),
                eq(NOW.plus(PasswordResetService.TOKEN_LIFETIME)));
        var sentToken = ArgumentCaptor.forClass(String.class);
        verify(notifier).send(eq("a@b.kz"), sentToken.capture());

        assertNotEquals(sentToken.getValue(), storedHash.getValue());
        assertEquals(PasswordResetService.hash(sentToken.getValue()), storedHash.getValue());
        assertTrue(sentToken.getValue().length() >= 43);
        verify(resets).deleteForAccount(ACCOUNT); // прежние токены аннулируются
        verify(resets).deleteExpired(NOW);
    }

    @Test
    void tooFrequentRequestIsIgnored() {
        knownAccount();
        when(resets.latestCreatedAt(ACCOUNT)).thenReturn(Optional.of(NOW.minusSeconds(10)));

        service.requestReset("a@b.kz");

        verify(resets, never()).insert(any(), any(), any(), any(), any());
        verifyNoInteractions(notifier);
    }

    @Test
    void requestAllowedAfterTheInterval() {
        knownAccount();
        when(resets.latestCreatedAt(ACCOUNT)).thenReturn(Optional.of(NOW.minusSeconds(61)));

        service.requestReset("a@b.kz");

        verify(notifier).send(eq("a@b.kz"), any());
    }

    @Test
    void deliveryFailureDoesNotLeakToCaller() {
        knownAccount();
        when(resets.latestCreatedAt(ACCOUNT)).thenReturn(Optional.empty());
        doThrow(new IllegalStateException("smtp down")).when(notifier).send(any(), any());

        assertDoesNotThrow(() -> service.requestReset("a@b.kz"));
    }

    @Test
    void resetChangesPasswordAndRevokesOtherTokens() {
        when(resets.consume(PasswordResetService.hash("good-token"), NOW)).thenReturn(Optional.of(ACCOUNT));

        service.reset(" good-token ", "BrandNew123!");

        var newHash = ArgumentCaptor.forClass(String.class);
        verify(accounts).updatePassword(eq(ACCOUNT), newHash.capture());
        assertNotEquals("BrandNew123!", newHash.getValue());
        assertTrue(encoder.matches("BrandNew123!", newHash.getValue()));
        verify(resets).deleteForAccount(ACCOUNT);
    }

    @Test
    void invalidOrExpiredTokenIs400AndPasswordUntouched() {
        when(resets.consume(any(), any())).thenReturn(Optional.empty());

        var e = assertThrows(ResponseStatusException.class, () -> service.reset("expired-token", "BrandNew123!"));

        assertEquals(400, e.getStatusCode().value());
        verifyNoInteractions(accounts);
    }

    @Test
    void weakPasswordIsRejectedWithoutBurningTheToken() {
        var e = assertThrows(ResponseStatusException.class, () -> service.reset("good-token", "short"));
        assertEquals(400, e.getStatusCode().value());
        verifyNoInteractions(resets, accounts);
    }

    @Test
    void blankOrMissingTokenIs400() {
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.reset(null, "BrandNew123!")).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.reset("  ", "BrandNew123!")).getStatusCode().value());
        verifyNoInteractions(resets, accounts);
    }
}
