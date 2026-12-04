# Order Saga: Event-Driven Microservices

[![CI](https://github.com/msalman6040/order-saga-microservices/actions/workflows/ci.yml/badge.svg)](https://github.com/msalman6040/order-saga-microservices/actions/workflows/ci.yml)
![Java 17](https://img.shields.io/badge/Java-17-orange)
![Spring Boot 3.3](https://img.shields.io/badge/Spring%20Boot-3.3-brightgreen)
![Apache Kafka](https://img.shields.io/badge/Apache%20Kafka-3.8-black)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue)

Three independent services (orders, payments and inventory) complete a purchase together **without a shared database or distributed transaction**. They coordinate through **Kafka events** using the **saga pattern**. When a later step fails, earlier steps are **compensated automatically**: if a paid order turns out to be out of stock, the customer is refunded.

The project focuses on the problems that make distributed systems hard and shows the standard solution to each:

| Problem | Solution used here |
|---|---|
| A service saves its data but crashes before publishing the event (or the reverse) | **Transactional outbox**: the event row commits in the same DB transaction as the change, and a relay publishes it |
| Kafka delivers a message twice | **Idempotent consumer (inbox)**: processed event IDs are stored with the change, so redeliveries are skipped |
| Events from different services arrive out of order | An **order state machine** that accepts any valid path and never moves backwards |
| One bad message blocks a partition forever | Retries with back-off, then a **dead-letter topic** (`<topic>.DLT`) |
| Two orders race for the last item or the same wallet | **Pessimistic row locks**, taken in a fixed order so they can't deadlock |
| Clients need one address and request tracing | **API gateway** (Spring Cloud Gateway) with **correlation IDs** |

## The saga

```mermaid
sequenceDiagram
    participant C as Client
    participant G as API Gateway
    participant O as order-service
    participant P as payment-service
    participant I as inventory-service
    C->>G: POST /api/orders
    G->>O: route
    O-->>C: 202 Accepted (PENDING)
    O--)P: OrderCreated (order.events)
    alt wallet can pay
        P--)I: PaymentCompleted (payment.events)
        P--)O: PaymentCompleted → PAID
        alt in stock
            I--)O: InventoryReserved → CONFIRMED
        else out of stock (compensation)
            I--)P: InventoryRejected
            I--)O: InventoryRejected → CANCELLED
            P--)O: PaymentRefunded → REFUNDED
        end
    else insufficient funds
        P--)O: PaymentFailed → REJECTED
    end
```

The order service's state machine:

```
PENDING ─► PAID ─► CONFIRMED
   │         └───► CANCELLED ─► REFUNDED
   └─► REJECTED
```

Events from different topics can overtake each other, so `PENDING → CONFIRMED` is allowed directly. A late `PaymentCompleted` arriving after `CONFIRMED` is then ignored instead of moving the order backwards.

## Services

| Service | Port | Owns | Consumes | Publishes |
|---|---|---|---|---|
| `api-gateway` | 8080 | Routing, correlation IDs, demo UI | n/a | n/a |
| `order-service` | 8081 | Orders, catalog prices | payment + inventory events | `OrderCreated` |
| `payment-service` | 8082 | Wallets, payments | `OrderCreated`, `InventoryRejected` | `PaymentCompleted/Failed/Refunded` |
| `inventory-service` | 8083 | Stock, reservations | `PaymentCompleted` | `InventoryReserved/Rejected` |
| `common` | n/a | Event contracts, outbox, inbox, Kafka config | n/a | n/a |

Each service has **its own database** (`orders`, `payments`, `inventory`) and talks to the others only through events. Messages are keyed by order ID, so all of one order's events land on the same partition, in order.

## Run it

```bash
cp .env.example .env
docker compose up --build
```

Open **http://localhost:8080**, place orders and watch each saga timeline update live alongside wallet balances and stock. Things to try:

- **alice** buys a keyboard: `CONFIRMED`
- **bob** (balance $40) buys a keyboard: `REJECTED` (insufficient funds)
- anyone buys a **USB-C hub** (starts with 0 stock): `PAID → CANCELLED → REFUNDED`, and the wallet balance comes back

Or use the API:

```bash
curl -X POST localhost:8080/api/orders -H 'Content-Type: application/json' \
  -d '{"customerId":"alice","lines":[{"sku":"KB-01","quantity":1}]}'
curl localhost:8080/api/orders/<id>          # status + full timeline
curl localhost:8080/api/accounts             # wallets
curl localhost:8080/api/inventory            # stock
```

## Tests

`mvn verify` runs each service against an **embedded Kafka broker**, and GitHub Actions does the same on every push.

- **order-service:**
  - the outbox publishes `OrderCreated`
  - happy path ends `CONFIRMED`
  - a failed payment ends `REJECTED`
  - the compensation path ends `REFUNDED`
  - out-of-order and duplicate events are harmless
  - bad orders are rejected
  - every state machine transition is tested
- **payment-service:**
  - a redelivered event charges exactly once
  - insufficient funds or an unknown customer fails the payment
  - an inventory rejection refunds the wallet in full
- **inventory-service:**
  - a redelivered event reserves exactly once
  - an order with one unavailable item reserves nothing at all
  - unknown products are rejected, and restocking makes stock available
- **common:** event serialization round-trips, and malformed messages fail as non-retryable
- **api-gateway:** routes are registered and correlation IDs are added or preserved

## Production notes

- The outbox relay polls. At scale, **Debezium CDC** would stream the outbox table instead, and `SELECT … FOR UPDATE SKIP LOCKED` would let several relay instances share the work.
- Delivery is at-least-once end to end, and the inbox makes the *effects* exactly-once.
- Schema changes would go through Flyway migrations rather than `ddl-auto=update`.

## Tech

Java 17 · Spring Boot 3.3 · Spring Kafka · Spring Cloud Gateway · Spring Data JPA · PostgreSQL 16 · H2 · Apache Kafka 3.8 (KRaft) · Docker Compose · JUnit 5 · Embedded Kafka · Awaitility · GitHub Actions

---
Built by **Muhammad Salman**, [github.com/msalman6040](https://github.com/msalman6040)
