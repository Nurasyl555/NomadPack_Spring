# Quality & Observability Guide (Role D)

## 1. Actuator Health Probes & Readiness (DB Included)

All database-backed services expose `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, and `/actuator/prometheus`.

```properties
management.endpoints.web.exposure.include=health,prometheus
management.endpoint.health.probes.enabled=true
management.endpoint.health.group.readiness.include=readinessState,db
management.endpoint.health.show-details=always
```

## 2. Structured Logging with `correlationId`

- `api-gateway` (`Routes.correlationId()`) sets/forwards `X-Correlation-Id`.
- `common` auto-configures `CorrelationIdFilter` (`kz.nomadpack.common.logging.CorrelationIdFilter`) for every WebMVC service, binding `correlationId` into SLF4J `MDC`.
- All services emit structured JSON logs via `logging.structured.format.console=logstash` (disabled in `test` profile for readable console test output).

## 3. Prometheus Custom Business Metrics (`rental-service`)

- `nomadpack_rentals_confirmed_total` — count of confirmed rental orders.
- `nomadpack_rentals_rejected_total{reason=...}` — count of rejected orders (`INSUFFICIENT_BUDGET`, `PAYMENT_DECLINED`).
- `nomadpack_rentals_cancelled_total` — count of cancelled orders.
- `nomadpack_rentals_amount` — distribution summary of confirmed rental amounts.

Scraped every 10s by Prometheus (`ops/prometheus.yml`).

## 4. Testcontainers Integration Test Template

Services can copy the `@ServiceConnection` pattern from `rental-service/src/test/java/kz/nomadpack/rental/RentalServiceIntegrationTest.java`:

```java
@Container
@ServiceConnection
static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

@Container
@ServiceConnection
static KafkaContainer kafka = new KafkaContainer("apache/kafka-native:3.8.1");
```

Note: `@Testcontainers(disabledWithoutDocker = true)` keeps `mvn test` working when Docker is stopped while executing full integration tests whenever Docker is available.
