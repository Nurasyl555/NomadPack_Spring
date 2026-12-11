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

## Локальный стенд для защиты

Выполняйте команды из корня проекта. Для запуска бэкенда нужен Docker с Compose v2, для демо-скрипта — Python 3. По умолчанию Gateway занимает порт 8080, Prometheus — 9090, PostgreSQL каталога — 55432.

### 1. Настройте окружение и демо-администратора

```sh
cp -n .env.example .env
```

Откройте локальный `.env`. Для первого запуска задайте `GEAR_DB_PASSWORD` и `APP_DB_PASSWORD`. При повторном запуске сохраните пароли существующих баз. Для `JWT_SECRET` используйте результат `openssl rand -hex 32`. Локальный файл с секретами должен оставаться вне Git.

Для показа прав администратора заполните обе переменные в том же файле:

- `BOOTSTRAP_ADMIN_EMAIL` — свободный адрес, например `admin-demo@example.test`.
- `BOOTSTRAP_ADMIN_PASSWORD` — пароль длиной от 8 символов.

При старте `identity-service` создаёт аккаунт с ролью `ROLE_ADMIN`. Если email уже занят, сервис сохраняет текущую роль и пароль этого аккаунта. Для демо в таком случае укажите свободный адрес. После изменения переменных на уже работающем стенде выполните `docker compose up -d --wait identity-service`.

### 2. Поднимите стенд и проверьте вход

```sh
docker compose config --quiet
docker compose up --build -d --wait
docker compose ps
export GATEWAY_URL="http://$(docker compose port api-gateway 8080)"
curl -fsS "$GATEWAY_URL/actuator/health"
```

Команда `docker compose port` определяет фактический порт Gateway, в том числе при `GATEWAY_PORT=18080`. Для проверки администратора откройте Swagger UI по адресу `$GATEWAY_URL/swagger-ui/index.html`. В разделе «Аккаунты и вход» выполните `POST /api/v1/auth/login` с email и паролем из `.env`. Введите выданный `accessToken` в **Authorize** и вызовите `GET /api/v1/users/me`. В ответе поле `role` должно содержать `ROLE_ADMIN`.

### 3. Покажите аренду, отказ и метрику

1. Откройте [Prometheus](http://localhost:9090), введите запрос ниже, нажмите **Execute** и запишите текущее значение в режиме **Table**. Если ряд ещё не появился, дождитесь первого сбора метрик. На [странице Targets](http://localhost:9090/targets) у `rental-service:8080` должен быть статус **UP**.

   ```promql
   nomadpack_rentals_confirmed_total{instance="rental-service:8080"}
   ```

2. В том же терминале, где задан `GATEWAY_URL`, запустите оба сценария одной командой. Скрипт сам регистрирует туриста и работает через Gateway.

   ```sh
   python3 scripts/demo_expedition.py
   ```

3. **Успешная аренда.** Для зимнего похода с бюджетом 50 000 скрипт добавляет спальник и палатку в аренду. Покажите в выводе заказ `CONFIRMED`, поход `READY_FOR_EXPEDITION` и уменьшение остатка каждой вещи на одну единицу.
4. **Отказ по бюджету.** Для второго похода с теми же вещами бюджет равен 1. Покажите заказ `REJECTED`, причину `INSUFFICIENT_BUDGET`, поход `PACKING_FAILED` и одинаковые остатки до и после отказа.
5. Вернитесь в Prometheus. Через один интервал сбора (10 секунд) повторите запрос. Если параллельно никто не оформлял аренду и сервис не перезапускался, счётчик вырастет **ровно на 1**: из двух заказов подтвердился только первый.

Для остановки выполните `docker compose down`. Именованные тома сохраняют пользователей, походы и остатки между запусками. Для проверки Java-модулей на компьютере с Java 21, Maven и работающим Docker выполните `mvn verify`.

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
