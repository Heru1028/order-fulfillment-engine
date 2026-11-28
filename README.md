# FulfillStream — Event-Driven Order Fulfillment & Inventory Engine

A production-style **Event-Driven Order Fulfillment, Warehouse Inventory & Shipment Platform** built with **Next.js 15 (React + TypeScript + Tailwind CSS)**, **Java 21 + Spring Boot 3**, **PostgreSQL 16**, and **Apache Kafka (KRaft mode)**.

---

## Architecture Highlights

- **Transactional Outbox Pattern (`outbox_events`):** Domain mutations and outbox rows commit in the same PostgreSQL ACID transaction; a scheduled relay publishes reliably to Kafka so DB state and event streams never drift.
- **Choreographed Order Saga:**
  1. `POST /api/orders` (with `Idempotency-Key` support) → writes `PENDING` order + `ORDER_CREATED` outbox event.
  2. `InventoryConsumer` (`orders.created`) → reserves stock atomically using **JPA `@Version` Optimistic Locking** and emits `INVENTORY_RESERVED` or `INVENTORY_REJECTED` (compensating/cancelling the order).
  3. `ShippingConsumer` (`inventory.events`) → generates carrier tracking number and emits `SHIPMENT_DISPATCHED`.
  4. `OrderSagaConsumer` (`shipping.events`) → transitions order to `COMPLETED` and appends immutable `order_timeline` audit entries.
- **Idempotent Kafka Consumers (`processed_events`):** Composite key `(event_id, consumer_group)` ensures at-least-once Kafka delivery produces exactly-once side effects.
- **Dead Letter Topic (DLT) & One-Click UI Replay:** Spring Kafka `DefaultErrorHandler` + `DeadLetterPublishingRecoverer` retries transient failures and archives exhausted messages into `dead_letter_events` for inspection and one-click replay in Next.js.
- **Real-Time Server-Sent Events (SSE):** Live Kafka events stream directly from Spring Boot to the Next.js Operations Control Tower without polling lag.
- **Built-in Demo Controls:** Fire 15 concurrent orders in one click or toggle **Carrier Outage Mode** to watch retries, DLT capture, and replay recovery live.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Frontend** | Next.js 15 (App Router), React 19, TypeScript, Tailwind CSS, Lucide Icons, SSE (`EventSource`) |
| **Backend** | Java 21, Spring Boot 3.4, Spring Kafka, Spring Data JPA, Spring Security (JWT), Flyway, Springdoc OpenAPI |
| **Messaging** | Apache Kafka 3.8.1 (KRaft mode — no ZooKeeper), Kafka UI |
| **Database** | PostgreSQL 16 (Flyway migrations, optimistic locking) |
| **DevOps** | Docker Compose, GitHub Actions CI |

---

## Quick Start (Docker Compose)

```bash
cp .env.example .env
docker compose up -d --build
```

Once healthy, open:
- **Next.js Operations Dashboard:** http://localhost:3000 (click **One-Click Demo Operator Sign In**)
- **Swagger / OpenAPI Docs:** http://localhost:8080/swagger-ui.html
- **Apache Kafka UI:** http://localhost:8085
- **PostgreSQL 16:** `localhost:5435` (`fulfillment` / `fulfillment_user` / `fulfillment_pass`)

### Demo Credentials
- **Operator:** `operator@fulfillment.dev` / `demo1234`
- **Admin:** `admin@fulfillment.dev` / `admin1234`

---

## Interactive Demo Walkthrough

1. **Happy Path & Concurrency:** Click **Fire 15 Concurrent Orders** on the Control Tower and watch the Live Kafka Stream, Order Status badges, and Warehouse Inventory `@Version` counters update in real time.
2. **Saga Compensation:** Click **New Order**, choose `SKU-RACK-42U` with quantity `500`, and watch the order automatically compensate to `CANCELLED` with the exact stock-shortage reason in its Saga Timeline.
3. **Fault Injection & DLT Replay:**
   - Toggle **Carrier Outage: ON** in the Control Tower.
   - Submit a new order — `ShippingConsumer` fails with simulated 503 errors, retries, and routes the event to `inventory.events.dlt`.
   - Open **DLT & Replay**, inspect the error and JSON payload, toggle **Carrier Outage: OFF**, and click **Replay Event** — the order immediately ships and completes!

---

## Running Tests Locally

### Backend (JUnit 5 + `@EmbeddedKafka`)
```bash
cd backend
mvn test
```

### Frontend (Lint & Production Build)
```bash
cd frontend
npm install
npm run lint
npm run build
```
