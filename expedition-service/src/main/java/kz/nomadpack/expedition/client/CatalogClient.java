package kz.nomadpack.expedition.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/** Синхронный REST-клиент к gear-catalog-service (C) с Resilience4j Circuit Breaker. */
@Component
public class CatalogClient {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GearInfo(long id, String name, String category, int weightGrams,
                           int minTemperatureC, BigDecimal rentalPrice) {}

    private final RestClient http;
    private final CircuitBreaker breaker;

    public CatalogClient(RestClient.Builder builder, @Value("${catalog.url}") String url) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        this.http = builder.baseUrl(url).requestFactory(factory).build();

        // Circuit Breaker настраивается в коде. 404 (ResponseStatusException) в статистику сбоев не входит.
        var config = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .permittedNumberOfCallsInHalfOpenState(3)
                .ignoreExceptions(ResponseStatusException.class)
                .build();
        this.breaker = CircuitBreakerRegistry.of(config).circuitBreaker("catalog");
    }

    /** Вес и характеристики вещи из каталога. Недоступен каталог или цепь открыта: 503. */
    public GearInfo fetch(long gearItemId, String bearerToken) {
        try {
            return breaker.executeSupplier(() -> call(gearItemId, bearerToken));
        } catch (CallNotPermittedException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Gear catalog is temporarily unavailable (circuit open)");
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Gear catalog is unavailable, try again later");
        }
    }

    private GearInfo call(long gearItemId, String bearerToken) {
        try {
            return http.get().uri("/api/v1/gear/{id}", gearItemId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                    .retrieve().body(GearInfo.class);
        } catch (HttpClientErrorException.NotFound e) {
            // Нет такой вещи: ошибка пользователя, а не сбой каталога
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Gear item " + gearItemId + " not found in catalog");
        }
    }
}
