# Tomato Live

Order dispatch and live tracking backend. Tomato does 50,000 orders a day in one city. When food is ready, the nearest free rider must be assigned within seconds. No order may go to two riders, no rider may take more than they can carry, and customers must see the rider move live with an ETA.

See [ARCHITECTURE.md](ARCHITECTURE.md).

## Setup

To be added with the code.

`.env.example`: to be added. The deployment needs the payment webhook secret and the env flag that enables the eval hook.

## Live link

To be added. OpenAPI docs are at `/docs`.

## Test logins

To be added for the customer, restaurant, rider and admin roles.

## Required endpoints

- `POST /api/orders` (with an `Idempotency-Key` header)
- `POST /api/orders/:id/status`
- `GET /api/orders/:id` (order JSON includes `id`, `status`, `total`)
- `GET /api/orders/:id/track` (SSE), or a documented WebSocket channel
- `POST /api/riders/:id/location`
- `GET /api/riders/:id/offers`
- `POST /api/riders/:id/offers/:offerId/accept`
- `POST /api/payments/webhook`
- `POST /api/support/ask`
- `POST /api/eval/actors` (enabled by env flag)

## Feature status

| Requirement | Status |
|---|---|
| M1 Auth and roles, validation, one error format | Not started |
| M2 Order state machine, idempotent order creation | Not started |
| M3 Rider locations, offline after 60 seconds | Not started |
| M4 Dispatch with 30 second accept window | Not started |
| M5 Live tracking with ETA | Not started |
| M6 Signed, idempotent payment webhook | Not started |
| M7 AI support and delay reasons | Not started |
| G1 Integration tests for dispatch races | Not started |
| G2 Simulator: 200 orders, 100 moving riders | Not started |
| Bonus: batching, surge-aware assignment, rate limiting | Not started |

