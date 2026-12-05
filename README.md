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

## Checkpoint 2 · локальный запуск

Требуются Docker с Compose и свободный порт 8080. При первом запуске скопируйте
`.env.example` в `.env`. Замените демонстрационные пароли и JWT_SECRET (минимум
32 случайных байта). Если файл уже существует, добавьте недостающие переменные,
сохранив пароль существующей базы каталога. Для другого порта задайте GATEWAY_PORT.

```sh
docker compose up --build -d --wait
docker compose ps
python3 scripts/checkpoint2.py
```

Сценарий регистрирует отдельного туриста, проверяет отказ для запроса без JWT и
с неверным JWT, входит через Gateway и получает карточку снаряжения. Затем
expedition-service публикует проверочное событие в Kafka (топик
`checkpoint.delivery`). Rental-service сохраняет квитанцию в своей PostgreSQL.
Сценарий сверяет ID события, пользователя и X-Correlation-Id через Gateway.
При другом порте передайте скрипту GATEWAY_URL, например http://127.0.0.1:18080.
Событие предназначено для проверки транспорта на Checkpoint 2. Полная сага
резервирования описана в docs/flow.md и остаётся задачей владельцев сервисов.

Корневая сборка Java 21 запускается через `mvn verify`. Prometheus внутри сети
Compose собирает /actuator/prometheus со всех пяти приложений. Базы и Kafka
используют именованные тома. Для остановки выполните `docker compose down`.
