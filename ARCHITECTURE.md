# Architecture

One deployable with clear modules: Order API, dispatch worker, rider location ingestion and realtime gateway.

## Diagram

```mermaid
flowchart LR
  C[Customer, restaurant, rider, admin] --> API[Order API]
  P[Mock payment provider] -->|signed webhook| API
  C -->|pings every 5 seconds| L[Rider location ingestion]
  API -->|order READY| Q[[Queue]]
  Q --> W[Async dispatch worker]
  L --> S[(Location store)]
  W --> S
  API --> DB[(Data store)]
  W --> DB
  DB --> G[Realtime gateway: SSE or WebSocket]
  S --> G
  G --> C
```

Dispatch never runs inside the HTTP request.

## Data model

| Entity | Data named in the brief |
|---|---|
| Customer | id, token |
| Restaurant | id, token |
| Rider | id, token, capacity, location |
| Order | id, status, total, Idempotency-Key |
| Offer | offer_id, order_id, rider, 30 second accept window |
| Payment event | id, type, order_id, amount |

Order states: `PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED`, with cancellation rules. Only legal transitions are allowed.

## Rules the design must hold

- Never two riders for one order.
- Never more than capacity for one rider.
- An offer not accepted within 30 seconds moves to the next rider.
- Riders silent for 60 seconds go offline.
- An order is accepted only after payment succeeds.
- AI support answers from real order data through tool calls and never invents a status.

## Trade-offs

To be recorded as each decision is implemented.
