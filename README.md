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

## Веб-интерфейс NomadPack

Для локальной разработки нужны Node.js 22.12+ и работающий Docker Compose с Gateway.
После настройки корневого `.env` запустите из корня проекта:

```sh
GATEWAY_PORT=18080 docker compose up -d --wait
cd frontend
npm ci
GATEWAY_URL=http://127.0.0.1:18080 npm run dev
```

Откройте http://localhost:5173. Если Gateway уже работает на стандартном порту
8080, достаточно `npm run dev`. Все запросы браузера идут на `/api/v1`;
Vite проксирует их на Gateway. Для проверки сборки выполните `npm run build`.
Для локального просмотра сборки используйте `GATEWAY_URL=http://127.0.0.1:18080 npm run preview`.

### Демонстрация

1. Зарегистрируйте туриста и создайте «Зимний поход на БАО» с температурой −10 °C,
   лимитом 15 000 г и бюджетом 50 000.
2. В каталоге посмотрите свободный остаток зимнего спальника и штормовой палатки.
   В рюкзаке добавьте по одной единице каждого предмета с источником «Аренда».
3. Подтвердите поход. Дождитесь статуса «Поход готов» и подтверждения заказа.
   Сверьте остатки с каталогом. При задержке Kafka нажмите «Обновить заказ и остатки».
4. Повторите сценарий в новом походе с бюджетом 1. Заказ будет отклонён по бюджету,
   свободный остаток сохранится.
5. Для демо ролей войдите в аккаунт гида или администратора. После смены роли
   войдите повторно для получения JWT с актуальными правами.

Фото гор на странице входа и в списке походов — [Unsplash](https://images.unsplash.com/photo-1464822759023-fed622ff2c3b).
