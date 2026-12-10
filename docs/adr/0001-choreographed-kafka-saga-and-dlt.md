# ADR 0001: Choreographed Kafka Saga with Compensation and Dead-Letter Topics

## Status
Accepted

## Context
Confirming an expedition requires coordinating state across three independent microservices (`expedition-service`, `rental-service`, and `gear-catalog-service`), each owning its own PostgreSQL database. Distributed two-phase commits (2PC) across services violate loose coupling and availability, while synchronous chained REST mutations risk partial updates if a downstream service times out.

## Decision
We use an **event-driven choreographed Saga over Apache Kafka**:

1. `expedition-service` validates weight limits and cold-weather Survival Check via a synchronous read-only REST call to `gear-catalog-service`, locks the `ExpeditionTrip` (`@Version`), transitions it to `PENDING_PROVISIONING`, and publishes `ExpeditionConfirmRequestedEvent` to `expedition.confirm.requested` (partition key = `expeditionId`).
2. `rental-service` consumes the request idempotently (unique `expedition_id`), evaluates budget limits and payment authorization, persists a `RentalOrder`, and publishes either `RentalConfirmedEvent` or `RentalRejectedEvent` to `rental.provisioning.results` (partition key = `expeditionId`).
3. **Success path:** `expedition-service` transitions the trip to `READY_FOR_EXPEDITION`, while `gear-catalog-service` idempotently decrements `available_quantity` and records `packed_gear`.
4. **Failure & compensation path:** On `RentalRejectedEvent` (e.g., `INSUFFICIENT_BUDGET` or `PAYMENT_DECLINED`), `expedition-service` compensates by rolling the trip status to `PACKING_FAILED`, keeping catalog stock untouched.
5. **Poison-pill handling:** Consumers configure bounded retries with `DefaultErrorHandler` and `DeadLetterPublishingRecoverer`, routing malformed or permanently failing payloads to `<topic>.DLT`.

## Consequences
- **Positive:** Services remain decoupled at write time, preserve event ordering per `expeditionId`, and tolerate transient downstream restarts.
- **Negative / Trade-offs:** Clients see eventual consistency (`202 Accepted` with `PENDING_PROVISIONING`) and must poll or query trip/rental endpoints for final state.
