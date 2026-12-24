# Architecture

One Spring Boot application with separate modules: `auth`, `order`, `payment`, `rider`, `dispatch`, `tracking`, `support`.

## Diagram

```mermaid
flowchart LR
  U[Customer, restaurant, rider, admin] --> API[REST API]
  P[Payment provider] -->|signed webhook| API
  API --> DB[(PostgreSQL)]
  API -->|rider pings| R[(Redis)]
  API -->|order READY| Q[dispatch_jobs table]
  Q --> W[Dispatch worker]
  W -->|nearest riders| R
  W -->|offers| DB
  DB --> T[Tracking, every second]
  R --> T
  T -->|Server-Sent Events| U
  API --> S[Support]
  S -->|get_order result| M[AI model]
```

Dispatch never runs inside the HTTP request.

## Data model

```mermaid
erDiagram
  users ||--o{ orders : "customer, restaurant, rider"
  orders ||--o{ order_items : has
  orders ||--o{ payment_events : receives
  orders ||--o| dispatch_jobs : "waits in"
  orders ||--o{ offers : has
  users ||--o{ offers : receives
```

| Table | Main fields |
|---|---|
| users | id, role, email, password_hash, capacity, lat, lng |
| orders | id, status, total, paid, rider_id, idempotency_key, request_hash, status_changed_at |
| order_items | order_id, name, quantity, price |
| payment_events | id (event id), order_id, amount |
| dispatch_jobs | order_id, next_attempt_at |
| offers | id, order_id, rider_id, status, expires_at |

Live rider positions are only in Redis: a geo set for "who is nearest" and a sorted set of last-ping times.

## Order states

`PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED`

A customer may cancel while PLACED, a restaurant while PLACED or ACCEPTED, and an admin any time before pickup. A restaurant cannot accept an unpaid order.

## How the rules are held

| Rule | Mechanism |
|---|---|
| One order per Idempotency-Key | Unique (customer_id, idempotency_key); a different body gives 422 |
| No conflicting status changes | Update applies only if the old status still matches |
| One live offer per order | Partial unique index on offers |
| One rider per order | Order is assigned only while rider_id is null |
| Capacity | Rider row is locked while active orders are counted |
| 30 second window | Accept checks expires_at using the database clock |
| Offline after 60 seconds | Stale riders are removed from Redis before each lookup |
| Payment counted once | Event id is the primary key |
| Forged or old webhooks | HMAC-SHA256 over time and raw body, 5 minute limit |

## Trade-offs

| Choice | Why | Cost |
|---|---|---|
| One application, not microservices | Simple to build and deploy alone | Parts cannot scale separately |
| Queue in a PostgreSQL table | Saved in the same transaction as READY; no extra broker | Polled every 500 ms |
| Rider positions only in Redis | Frequent writes stay off the database | No location history |
| Server-Sent Events | Updates only flow to the customer | One open connection per viewer, held in one instance |
| ETA from straight-line distance, 20 km/h, road factor 1.3 | No map service needed | Ignores traffic and real roads |
| Delay reason from fixed rules | Explainable, and the model cannot invent it | Fixed time limits |
| Model has one tool with no arguments | It cannot read another customer's order | It can only answer about one order |

## AI support

The server checks that the user may see the order, then lets the model call `get_order`. Status and delay reason in the response always come from the database. A rule-based answer is used if there is no key, the call fails, the model skips the tool, or its text names a different status. The text check covers upper-case status words only, so other wording in the model's answer is not verified.

## Limits

Rate limiting covers only login and AI support. No refunds or order batching. Tracking assumes a single instance. At 50,000 orders a day, the next steps would be running several instances, sharing tracking updates between them, and load testing.
