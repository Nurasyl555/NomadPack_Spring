# ADR 0003: Open-Source Libraries for Resilience, API Aggregation, and Testing

## Status
Accepted

## Context
Per project rules (Section 8), open-source libraries outside standard Spring Boot starters must be documented in an ADR with explicit rationale. We needed fault-tolerant synchronous catalog lookups, unified OpenAPI browsing at the gateway, and realistic integration testing.

## Decision
We selected the following open-source libraries:

1. **`io.github.resilience4j:resilience4j-circuitbreaker` (2.3.0)** in `expedition-service`: wraps synchronous `RestClient` lookups to `gear-catalog-service` with sliding-window failure detection and fast-fail `503 Service Unavailable` fallback when the catalog is down, ignoring client `404 Not Found` errors so user typos do not trip the circuit.
2. **`org.webjars:swagger-ui` (5.32.0)** in `api-gateway`: serves a single aggregated Swagger UI (`/swagger-ui/index.html`) combining the OpenAPI 3.0 contracts of all four domain services behind one origin and one Bearer token prompt.
3. **`org.testcontainers:postgresql` & `org.testcontainers:kafka` (with `spring-boot-testcontainers`)**: runs real `postgres:16-alpine` and `apache/kafka-native` containers via `@ServiceConnection` during `mvn verify` so Flyway migrations, SQL queries, Kafka listeners, and DLT routing are verified against production engines.

## Consequences
- **Positive:** Lightweight dependencies with no code generation, fast failure recovery on inter-service REST calls, and high-confidence integration tests.
- **Negative / Trade-offs:** Static OpenAPI JSON specs in `api-gateway` must be kept in sync when controller endpoints change, and running full Testcontainers suites requires a local Docker daemon.
