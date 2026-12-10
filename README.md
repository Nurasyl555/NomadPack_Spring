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
- [docs/security.md](docs/security.md) — JWT contract, role rules, and ownership enforcement guide.
- [docs/quality.md](docs/quality.md) — Actuator probes, structured logging, Prometheus metrics, and Testcontainers guide.
- [docs/adr/](docs/adr/) — Architecture Decision Records (Kafka Saga & DLT, stateless HS256 JWT, third-party libraries).
- [http/demo.http](http/demo.http) — Full HTTP request collection for the live defence demo scenario.

## Checkpoint 2 · локальный запуск

Требуются Docker с Compose и свободный порт 8080. При первом запуске скопируйте
`.env.example` в `.env`. Замените демонстрационные пароли и JWT_SECRET (минимум
32 символа, для генерации используйте `openssl rand -hex 32`). Если файл уже существует, добавьте недостающие переменные,
сохранив пароль существующей базы каталога. Для другого порта задайте GATEWAY_PORT.

Identity слушает порт 8081 внутри Compose. Gateway передаёт в сервис
`/api/auth/**`, `/api/users/**` и `/api/admin/**`. Прежние пути с префиксом
`/api/v1` также поддерживаются. Публичные операции — регистрация и вход.
`JWT_EXPIRATION_MINUTES` задаёт срок новых токенов в минутах (по умолчанию 60).
Модули команды наследуют `kz.nomadpack:nomadpack-parent:0.1.0-SNAPSHOT`.
Базовый пакет — `kz.nomadpack`, Java 21, Spring Boot 3.5.8.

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

## Каталог и личный гардероб

Все запросы проходят через Gateway с Bearer JWT. Страница каталога содержит
массив `content` и объект `page` с номером, размером и общим числом записей.
Нумерация начинается с нуля, по умолчанию 20 записей, максимум 100. Например:

```text
GET /api/v1/gear?category=TENT&maxWeightGrams=2500&season=EXTREME&waterproofRating=WATERPROOF&minPrice=4150&maxPrice=4200&page=0&size=2
```

Границы веса и цены включительные. Сезоны: SUMMER, WINTER, EXTREME, ALL_SEASON.
Влагозащита: NONE, RESISTANT, WATERPROOF. Объём задаётся в литрах, износ в процентах.
Единицы rentalPrice (валюта и период аренды) подлежат согласованию с владельцем rental-service.

POST /api/v1/gear принимает карточку без id и возвращает 201 с Location. Создание
доступно гиду и администратору. PUT и DELETE /api/v1/gear/{id} доступны администратору.
Удаление вещи, на которую ссылается гардероб, возвращает 409.
Новые пользователи получают ROLE_HIKER. Identity читает назначенную в БД роль при входе.

GET /api/v1/wardrobe возвращает собственные записи. POST принимает
`{"gearItemId":1}`. DELETE /api/v1/wardrobe/{id} принимает ID записи гардероба.
Добавление одной вещи повторно возвращает 409, попытка удалить чужую запись — 403.

Для проверки на локальном Compose запустите `python3 scripts/check_catalog.py`
(при другом порте задайте GATEWAY_URL). Скрипт регистрирует тестовых пользователей
и назначает роли гида и администратора двум созданным тестовым аккаунтам через
локальный контейнер identity-db. Каталожную вещь и запись гардероба он удаляет в конце проверки.

## Swagger UI

Откройте `/swagger-ui/index.html` на порту Gateway. Локальный стенд с GATEWAY_PORT=18080
доступен по адресу http://localhost:18080/swagger-ui/index.html. В меню страницы
выберите один из четырёх сервисов. Для первого входа выберите «Аккаунты и вход»,
вызовите register и login через **Try it out → Execute**. Скопируйте accessToken,
откройте «Каталог и гардероб», нажмите **Authorize** и вставьте токен без префикса Bearer.
Затем выполните GET /api/v1/gear/{id} с ID 1.

Контракты OpenAPI хранятся в api-gateway/src/main/resources/static/openapi.
При изменении контроллера обновляйте контракт соответствующего сервиса в том же PR.
