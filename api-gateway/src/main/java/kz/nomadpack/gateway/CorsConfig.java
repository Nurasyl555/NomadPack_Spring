package kz.nomadpack.gateway;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

/**
 * CORS для браузерного фронтенда: разрешён РОВНО ОДИН origin (CORS_ALLOWED_ORIGIN, по умолчанию http://localhost:3000).
 * Звёздочка, список и пустое значение запрещены. Куки не используются (JWT идёт в заголовке), поэтому
 * allowCredentials выключен. Обрабатывается на gateway до проверки JWT, чтобы preflight (OPTIONS) не получал 401.
 */
@Configuration
class CorsConfig {
    private static final String ORIGIN_PATTERN = "https?://[^/*,\\s]+";

    static CorsConfiguration policy(String origin) {
        if (origin == null || !origin.trim().matches(ORIGIN_PATTERN)) {
            throw new IllegalStateException(
                    "CORS_ALLOWED_ORIGIN must be one exact origin like https://app.example.com (no '*', list, or path)");
        }
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(origin.trim()));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Correlation-Id"));
        cors.setExposedHeaders(List.of("X-Correlation-Id", "Location"));
        cors.setAllowCredentials(false);
        cors.setMaxAge(3600L);
        return cors;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${CORS_ALLOWED_ORIGIN:http://localhost:3000}") String origin) {
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", policy(origin));
        return source;
    }
}
