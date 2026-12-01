# Team — NomadPack

**Project:** NomadPack — Expedition Loadout, Gear Catalog & Rental Platform  
**Course:** Backend Framework (Spring) — Endterm Group Project  
**Stack:** Java 21, Spring Boot 3.x, Maven, PostgreSQL, Apache Kafka, Spring Cloud Gateway, Resilience4j, Docker Compose

## Members & Ownership

| Role | Member | Owned Service | Cross-Cutting Area |
| :--- | :--- | :--- | :--- |
| **A — Security Lead** | Бөлегенова Аяулым | `identity-service` | JWT issuing & validation, API Gateway auth filter, `@PreAuthorize` role checks & resource ownership rules across all services |
| **B — Integration Lead** | Болатова Акниет | `expedition-service` (Core) | Kafka topics & event contracts, expedition confirmation Saga & compensation flow, Dead-Letter Topic (DLT) handling |
| **C — Platform Lead** | Сатбай Алихан | `gear-catalog-service` | Maven parent POM & `common` module, API Gateway (routing, correlation ID, aggregated Swagger UI), Dockerfiles, `docker-compose.yml` |
| **D — Quality Lead** | Калмаханбет Нұрасыл | `rental-service` | Testcontainers setup (PostgreSQL & Kafka), Actuator health probes, Prometheus metrics (including business metrics), structured logging with `correlationId` |

## Collaboration Rules

- Each member owns and writes at least **80%** of their assigned service.
- All changes are developed on feature branches and merged into protected `main` via Pull Requests.
- Each PR requires at least **1 approval** from a teammate; every member reviews at least one PR of every other member.
- No secrets (passwords, JWT secrets, credentials) are committed to Git; environment variables are documented in `.env.example`.
- Code freeze target: Git tag `v1.0.0` 24 hours before the Week 15 defence slot.
