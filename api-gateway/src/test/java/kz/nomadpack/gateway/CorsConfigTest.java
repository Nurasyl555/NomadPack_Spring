package kz.nomadpack.gateway;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class CorsConfigTest {
    @Test
    void allowsOnlyTheConfiguredOrigin() {
        var cors = CorsConfig.policy("http://localhost:3000");
        assertEquals("http://localhost:3000", cors.checkOrigin("http://localhost:3000"));
        assertNull(cors.checkOrigin("http://evil.example"));
        assertNull(cors.checkOrigin("http://localhost:3001"));
        assertNull(cors.checkOrigin("https://localhost:3000"));
    }

    @Test
    void doesNotAllowCredentialsAndLimitsHeaders() {
        var cors = CorsConfig.policy(" https://app.example.com ");
        assertNotEquals(Boolean.TRUE, cors.getAllowCredentials());
        assertEquals("https://app.example.com", cors.checkOrigin("https://app.example.com"));
        assertTrue(cors.getAllowedHeaders().contains("Authorization"));
        assertFalse(cors.getAllowedHeaders().contains("*"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  ", "*", "http://*.example.com", "http://a.com,http://b.com", "http://a.com/path", "localhost:3000"})
    void wildcardListAndMalformedOriginsAreRejected(String origin) {
        assertThrows(IllegalStateException.class, () -> CorsConfig.policy(origin));
    }
}
