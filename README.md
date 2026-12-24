# Tomato Live

Order dispatch and live tracking backend. Tomato does 50,000 orders a day in one city. When food is ready, the nearest free rider must be assigned within seconds. No order may go to two riders, no rider may take more than they can carry, and customers must see the rider move live with an ETA.

See [ARCHITECTURE.md](ARCHITECTURE.md).


## Setup

Needs JDK 17 or newer and Docker.

```bash
docker compose up -d
./mvnw spring-boot:run
```

API docs: http://localhost:8080/docs. Settings are listed in `.env.example`.

## Live link

API docs: https://tomato-live-lmmq.onrender.com/docs



## Authentication

Four roles: `CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`. Tokens are JWTs sent as `Authorization: Bearer <token>`.

- `POST /api/auth/register` creates a customer, restaurant or rider and returns a token. Admins cannot self-register.
- `POST /api/auth/login` returns a token.
- `GET /api/auth/me` returns the logged-in user.
- The admin account is created at startup from `ADMIN_EMAIL` and `ADMIN_PASSWORD`.
- `POST /api/eval/actors` creates test riders, restaurants and customers with tokens. It exists only when `EVAL_HOOKS_ENABLED=true`.
- Every error uses `{"error": {"code": "...", "message": "..."}}`.

On the docs page, click **Authorize** and paste a token to try protected endpoints.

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
| M1 Auth and roles, validation, one error format | In progress |
| M2 Order state machine, idempotent order creation | Not started |
| M3 Rider locations, offline after 60 seconds | Not started |
| M4 Dispatch with 30 second accept window | Not started |
| M5 Live tracking with ETA | Not started |
| M6 Signed, idempotent payment webhook | Not started |
| M7 AI support and delay reasons | Not started |
| G1 Integration tests for dispatch races | Not started |
| G2 Simulator: 200 orders, 100 moving riders | Not started |
| Bonus: batching, surge-aware assignment, rate limiting | Not started |


## Live tracking

`GET /api/orders/:id/track` is a Server-Sent Events stream. Send `Authorization: Bearer <token>`.
It emits an `update` event every second with `order_id`, `status`, `rider_id`, `rider_location` and `eta_seconds`,
and closes when the order is delivered or cancelled.

```bash
curl -N -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/orders/$ORDER_ID/track
```

## AI support

`POST /api/support/ask` with `{"question": "why is it late?", "order_id": "..."}` (`order_id` is optional).
The model reads the order through one tool that takes no arguments. Status and delay reason always come
from the database, and a rule-based answer is used if no model is available.
Operations staff can list late orders and their reasons at `GET /api/admin/delays`.
