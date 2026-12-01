# NomadPack — Architecture & Bounded Contexts (Checkpoint 1)

## 1. Domain Overview

**NomadPack** is a microservice backend for planning mountain hikes and expeditions. Hikers create expedition trips with weather constraints (e.g., `-15°C`), backpack weight limits, and budgets; browse a catalog of 100+ outdoor gear items; manage their personal gear wardrobe; assemble trip loadouts with real-time weight & survival checks; and rent missing equipment through an asynchronous provisioning/payment flow.

---

## 2. System Component & Context Map

```mermaid
flowchart LR
    Client["Client / HTTP Collection"] --> GW["API Gateway (Spring Cloud Gateway)"]

    GW -->|/api/v1/auth/**, /api/v1/users/**| ID["identity-service (A) - Users & JWT"]
    GW -->|/api/v1/expeditions/**| EXP["expedition-service (B, Core) - Trips & Loadouts"]
    GW -->|/api/v1/gear/**, /api/v1/wardrobe/**| CAT["gear-catalog-service (C) - Catalog & Wardrobe"]
    GW -->|/api/v1/rentals/**| RENT["rental-service (D) - Gear Rental & Billing"]

    ID --- DB_ID[("PostgreSQL: identity_db")]
    EXP --- DB_EXP[("PostgreSQL: expedition_db")]
    CAT --- DB_CAT[("PostgreSQL: catalog_db")]
    RENT --- DB_RENT[("PostgreSQL: rental_db")]

    EXP -. "Sync REST + Resilience4j Circuit Breaker" .-> CAT

    EXP <-->|Kafka Events| KAFKA["Apache Kafka + DLT"]
    CAT <-->|Kafka Events| KAFKA
    RENT <-->|Kafka Events| KAFKA
```

### Bounded Contexts

| Bounded Context | Service | Owner | Responsibility & Owned Data |
| :--- | :--- | :--- | :--- |
| **Identity & Access** | `identity-service` | A (Аяулым) | User registration, BCrypt credentials, roles (`ROLE_HIKER`, `ROLE_GUIDE`, `ROLE_ADMIN`), JWT issuance. |
| **Expedition Planning (Core)** | `expedition-service` | B (Акниет) | Trips/routes (`ExpeditionTrip`), backpack items (`LoadoutItem`), optimistic locking (`@Version`), weight limit & survival checks. |
| **Gear Catalog & Wardrobe** | `gear-catalog-service` | C (Алихан) | 100+ gear items (`GearItem`) with 5-filter paged search, gear specs/stock batches, hiker's personal owned gear (`PersonalWardrobeItem`), stock reservation status. |
| **Rental & Provisioning** | `rental-service` | D (Нұрасыл) | Rental orders (`RentalOrder`, `RentalOrderLine`), deposit/budget validation, conditional payment gateway (`@ConditionalOnProperty`), demo failure trigger. |

---

## 3. Ubiquitous Language Glossary

| Term | Definition |
| :--- | :--- |
| **Expedition Trip** | A planned hike or mountain expedition with destination, duration, minimum expected temperature (`°C`), backpack weight limit (`grams`), and budget. |
| **Gear Item** | A piece of outdoor equipment in the catalog (tents, sleeping bags, clothing, gadgets, kitchen) with weight (`g`), min temperature rating (`°C`), waterproofing, volume (`L`), price, wear level, and available rental stock. |
| **Loadout** | The specific list of gear items packed for an `ExpeditionTrip`, indicating whether each item comes from the hiker's personal wardrobe (`OWNED`) or requires rental (`RENTAL`). |
| **Personal Wardrobe** | The collection of gear items a hiker already owns and can pack without renting. |
| **Survival Check** | A core domain invariant in `expedition-service`: validates that total packed weight does not exceed the trip's `maxWeightGrams` and that critical safety gear matches the trip's `minTemperatureC` (e.g. cold-weather sleeping bag, shelter/tent, and first-aid kit for sub-zero routes). |
| **Gear Provisioning / Rental Order** | The financial & inventory reservation process executed by `rental-service` for all `RENTAL` items in an expedition loadout when the hiker confirms packing. |
| **Compensation** | Rolling back an `ExpeditionTrip` from `PENDING_PROVISIONING` to `PACKING_FAILED` / `CANCELLED` (and releasing reserved stock) if payment or rental provisioning fails. |

---

## 4. REST API Endpoints by Service (behind API Gateway `/api/v1`)

### 4.1 `identity-service` (Role A)
- `POST /api/v1/auth/register` — Register a new hiker/guide account (`201 Created`).
- `POST /api/v1/auth/login` — Authenticate with email/password and receive JWT (`200 OK`).
- `GET /api/v1/users/me` — Get current authenticated user profile (`200 OK`).
- `PUT /api/v1/users/me` — Update current user profile (`200 OK`).
- `GET /api/v1/users` — List all users (`ROLE_ADMIN` only, paged).
- `PATCH /api/v1/users/{id}/role` — Update user role (`ROLE_ADMIN` only).

### 4.2 `gear-catalog-service` (Role C)
- `GET /api/v1/gear` — Paged & filtered search across 100+ gear items (`category`, `maxWeightGrams`, `season`, `waterproofRating`, `minPrice`/`maxPrice`).
- `GET /api/v1/gear/{id}` — Get detailed gear item info (`200 OK` / `404`).
- `POST /api/v1/gear` — Create new gear item (`ROLE_ADMIN` / `ROLE_GUIDE`, `201 Created` with `Location`).
- `PUT /api/v1/gear/{id}` — Update gear item details or stock (`ROLE_ADMIN`).
- `DELETE /api/v1/gear/{id}` — Remove/archive gear item (`ROLE_ADMIN`, `204 No Content`).
- `GET /api/v1/wardrobe` — List current user's personal owned gear (ownership enforced).
- `POST /api/v1/wardrobe` — Add a gear item to personal wardrobe (`201 Created`).
- `DELETE /api/v1/wardrobe/{itemId}` — Remove item from personal wardrobe (`204 No Content`).

### 4.3 `expedition-service` — Core Service (Role B)
- `GET /api/v1/expeditions` — Paged & filtered list of expeditions (`season`, `minTemp`, `status`, `favorite`). Own trips for `ROLE_HIKER`; all/guided for `ROLE_GUIDE`/`ROLE_ADMIN`.
- `GET /api/v1/expeditions/{id}` — Get trip details with packed loadout (`@EntityGraph`/fetch join, no N+1; ownership enforced).
- `POST /api/v1/expeditions` — Create a new expedition trip (`201 Created` with `Location`).
- `PUT /api/v1/expeditions/{id}` — Update expedition constraints (weight limit, weather, budget).
- `DELETE /api/v1/expeditions/{id}` — Delete draft/cancelled expedition (`204 No Content`).
- `POST /api/v1/expeditions/{id}/loadout` — Add gear item from catalog or wardrobe to backpack; runs real-time weight & survival validation.
- `DELETE /api/v1/expeditions/{id}/loadout/{loadoutItemId}` — Remove item from backpack (`204 No Content`).
- `POST /api/v1/expeditions/{id}/confirm` — Run final Survival Check, lock trip (`@Version`), transition to `PENDING_PROVISIONING`, and trigger Kafka Saga.
- `PATCH /api/v1/expeditions/{id}/favorite` — Toggle trip as favorite.

### 4.4 `rental-service` (Role D)
- `GET /api/v1/rentals` — Paged & filtered list of rental orders (`status`, `expeditionId`; ownership enforced for `ROLE_HIKER`).
- `GET /api/v1/rentals/{id}` — Get rental order and line items (`200 OK`).
- `GET /api/v1/rentals/by-expedition/{expeditionId}` — Lookup rental status for an expedition.
- `POST /api/v1/rentals/{id}/cancel` — Cancel an active rental order (`ROLE_HIKER` owner or `ROLE_ADMIN`).
- `GET /api/v1/rentals/stats` — Summary metrics/counts (`ROLE_ADMIN` / `ROLE_GUIDE`).
- `POST /api/v1/rentals/simulate-payment` — Manual/admin test endpoint or test trigger inspection (`ROLE_ADMIN`).

---

## 5. Inter-Service Synchronous REST Calls

| Caller | Callee | Endpoint | Purpose | Resilience |
| :--- | :--- | :--- | :--- | :--- |
| `expedition-service` (B) | `gear-catalog-service` (C) | `GET /api/v1/gear/{id}` (or batch `GET /api/v1/gear/lookup?ids=...`) | Fetch authoritative weight (`grams`), `minTemperatureC`, `category`, and rental price when packing items or running Survival Check. | `RestClient` / `@HttpExchange` with connect & read timeouts + **Resilience4j Circuit Breaker** + fallback (returns degraded response / prevents silent failure so user sees `503` or cached/draft fallback mode). |

---

## 6. Security & Roles Summary

- **Gateway:** Validates JWT signature and expiration before routing; attaches `X-Correlation-Id` and forwards `Authorization` header downstream.
- **Services:** Each service validates JWT independently (stateless resource server / shared JWT filter from `common`).
- **3 Roles:**
  1. `ROLE_HIKER`: Creates/manages own expeditions, personal wardrobe, and own rental orders.
  2. `ROLE_GUIDE`: Can publish official expedition templates/gear recommendations and view guided trips.
  3. `ROLE_ADMIN`: Full management of gear catalog, stock, users, and rental administration.
- **Ownership Rule:** Hikers can only read, modify, pack, confirm, or cancel their own `ExpeditionTrip`, `PersonalWardrobeItem`, and `RentalOrder` (`403 Forbidden` on cross-user access).
