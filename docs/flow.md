# NomadPack — Event Flows & Kafka Contracts (Checkpoint 1)

## 1. Kafka Topics & Event Contracts

All event classes live in the shared `common` module (pure DTO records/classes, no domain logic).  
Message keys use `expeditionId.toString()` so all events for the same expedition are processed **in order** within the same partition.

| Topic Name | Producer | Consumers | Event Type(s) | Key |
| :--- | :--- | :--- | :--- | :--- |
| `expedition.confirm.requested` | `expedition-service` (B) | `rental-service` (D) | `ExpeditionConfirmRequestedEvent` | `expeditionId` |
| `rental.provisioning.results` | `rental-service` (D) | `expedition-service` (B), `gear-catalog-service` (C) | `RentalConfirmedEvent`, `RentalRejectedEvent` | `expeditionId` |
| `*.DLT` (Dead-Letter Topics) | Spring Kafka `DeadLetterPublishingRecoverer` | Ops / Demo inspection | Failed / malformed messages after retries | `expeditionId` (or original key) |

### Event Payloads (in `common`)

1. **`ExpeditionConfirmRequestedEvent`**
   - `eventId` (`UUID`), `occurredAt` (`Instant`), `correlationId` (`String`)
   - `expeditionId` (`UUID`), `userId` (`UUID`)
   - `tripBudget` (`BigDecimal`), `paymentToken` (`String` — supports `"DECLINE_TEST"` to trigger demo failure)
   - `rentalItems` (`List<RentalItemRequest>`: `gearItemId`, `quantity`, `unitPrice`)

2. **`RentalConfirmedEvent`**
   - `eventId` (`UUID`), `occurredAt` (`Instant`), `correlationId` (`String`)
   - `expeditionId` (`UUID`), `rentalOrderId` (`UUID`), `totalCharged` (`BigDecimal`)
   - `reservedItems` (`List<RentalItemRequest>`)

3. **`RentalRejectedEvent`**
   - `eventId` (`UUID`), `occurredAt` (`Instant`), `correlationId` (`String`)
   - `expeditionId` (`UUID`), `reason` (`String`, e.g. `INSUFFICIENT_BUDGET` or `PAYMENT_DECLINED`)

---

## 2. Business Process — Success Path

1. Hiker sends `POST /api/v1/expeditions/{id}/confirm` via API Gateway.
2. `expedition-service` (B) fetches gear metadata synchronously from `gear-catalog-service` (C) via REST (protected by Resilience4j Circuit Breaker).
3. `expedition-service` (B) enforces domain invariants (weight limit & Survival Check), updates `ExpeditionTrip.status = PENDING_PROVISIONING` using optimistic locking (`@Version`), and publishes `ExpeditionConfirmRequestedEvent`.
4. `rental-service` (D) consumes the event, validates trip budget / payment via the `@ConditionalOnProperty` payment gateway, creates `RentalOrder` (`CONFIRMED`), and publishes `RentalConfirmedEvent`.
5. `expedition-service` (B) consumes `RentalConfirmedEvent` and transitions trip to `READY_FOR_EXPEDITION` (increments Prometheus metric `nomadpack.expeditions.confirmed`).
6. `gear-catalog-service` (C) consumes `RentalConfirmedEvent` and marks the rented gear stock as reserved/packed (`PACKED`).

```mermaid
sequenceDiagram
    actor Hiker
    participant GW as API Gateway
    participant EXP as expedition-service (B)
    participant CAT as gear-catalog-service (C)
    participant K as Apache Kafka
    participant RENT as rental-service (D)

    Hiker->>GW: POST /api/v1/expeditions/{id}/confirm
    GW->>EXP: Forward with JWT + X-Correlation-Id
    EXP->>CAT: GET /api/v1/gear/lookup (REST + Circuit Breaker)
    CAT-->>EXP: Gear weights, min temps, prices
    EXP->>EXP: Enforce Weight & Survival Check + @Version lock
    EXP->>EXP: Save status = PENDING_PROVISIONING
    EXP->>K: Publish ExpeditionConfirmRequestedEvent (key=expeditionId)
    EXP-->>Hiker: 202 Accepted (PENDING_PROVISIONING)

    K->>RENT: Consume ExpeditionConfirmRequestedEvent
    RENT->>RENT: Validate budget & charge payment
    RENT->>RENT: Save RentalOrder (CONFIRMED)
    RENT->>K: Publish RentalConfirmedEvent (key=expeditionId)

    K->>EXP: Consume RentalConfirmedEvent
    EXP->>EXP: Update status = READY_FOR_EXPEDITION
    K->>CAT: Consume RentalConfirmedEvent
    CAT->>CAT: Reserve stock / mark gear PACKED
```

---

## 3. Business Process — Failure Path & Compensation

Failure can be triggered on demand during the demo by either:
- setting `paymentToken = "DECLINE_TEST"`, or
- submitting rental items whose cost exceeds the expedition's `budget`.

```mermaid
sequenceDiagram
    actor Hiker
    participant EXP as expedition-service (B)
    participant K as Apache Kafka
    participant RENT as rental-service (D)

    Hiker->>EXP: Confirm expedition (paymentToken="DECLINE_TEST" or over budget)
    EXP->>EXP: Survival Check passes, status = PENDING_PROVISIONING
    EXP->>K: Publish ExpeditionConfirmRequestedEvent (key=expeditionId)

    K->>RENT: Consume ExpeditionConfirmRequestedEvent
    RENT->>RENT: Payment / budget check FAILS
    RENT->>RENT: Save RentalOrder (REJECTED)
    RENT->>K: Publish RentalRejectedEvent (key=expeditionId, reason)

    K->>EXP: Consume RentalRejectedEvent
    EXP->>EXP: Compensate: status = PACKING_FAILED, release loadout lock
```

---

## 4. Retry & Dead-Letter Topic (DLT) Strategy

- Every Kafka consumer uses a `DefaultErrorHandler` with configured backoff retries (e.g., 3 attempts, 1s interval) and a `DeadLetterPublishingRecoverer`.
- Non-deserializable or permanently failing messages are routed to `<topic>.DLT` (e.g., `expedition.confirm.requested.DLT`, `rental.provisioning.results.DLT`) while preserving the correlation ID and exception headers for inspection during the live demo.
