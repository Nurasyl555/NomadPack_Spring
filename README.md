# NomadPack — Expedition Gear & Loadout Platform

Microservice-based backend built with **Java 21**, **Spring Boot 3.x**, **Spring Cloud Gateway**, **PostgreSQL**, **Apache Kafka**, **Resilience4j**, and **Docker Compose**.

## Architecture

- **`gateway`** — Single entry point (Spring Cloud Gateway): JWT verification, `X-Correlation-Id` propagation, routing, aggregated Swagger UI.
- **`identity-service`** (Role A) — User registration, login, roles (`ROLE_HIKER`, `ROLE_GUIDE`, `ROLE_ADMIN`), JWT issuance.
- **`expedition-service`** (Role B, Core) — Expedition trips, backpack loadouts, weight & cold-weather Survival Check invariants, `@Version` optimistic locking, Saga orchestrator.
- **`gear-catalog-service`** (Role C) — 100+ outdoor gear items seeded via Flyway, 5-filter paged search, personal gear wardrobe, stock reservation.
- **`rental-service`** (Role D) — Rental orders for missing gear, budget & payment simulation (`@ConditionalOnProperty`), failure trigger for compensation demo.
- **`common`** — Shared RFC 7807 `ProblemDetail` error handling, Kafka event contracts, shared security helpers (no domain logic).

## Documentation

- [TEAM.md](TEAM.md) — Team members, owned services, and cross-cutting responsibilities.
- [docs/architecture.md](docs/architecture.md) — Bounded context map, ubiquitous language glossary, REST APIs, and security rules.
- [docs/flow.md](docs/flow.md) — Kafka topics, event schemas, success path, compensation flow, and DLT policy.

## Planned Run Instructions

```bash
cp .env.example .env
docker compose up --build
```
