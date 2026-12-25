# Tomato Live

Order dispatch and live tracking backend. When food is ready, the nearest free rider is offered the order. No order goes to two riders, no rider takes more than they can carry, and the customer sees the rider move live with an ETA.

Java 17, Spring Boot, PostgreSQL, Redis. See [ARCHITECTURE.md](ARCHITECTURE.md).

## Live link

API docs: https://tomato-live-lmmq.onrender.com/docs

It runs on a free plan, so the first request after a quiet period can take a minute or more.

## Setup

Needs JDK 17 or newer and Docker.

```bash
docker compose up -d
./mvnw spring-boot:run
```

On Windows use `.\mvnw.cmd`. API docs: http://localhost:8080/docs.

Settings are environment variables, listed in `.env.example`. The app does not read a `.env` file by itself, so set them in the terminal or the host. For local testing set `EVAL_HOOKS_ENABLED=true` and `PAYMENT_WEBHOOK_SECRET`.

## Test logins

Use `POST /api/auth/login`. These are public demo accounts.

| Role | Email | Password |
|---|---|---|
| Customer | customer@demo.tomato.live | DemoPass123! |
| Restaurant | restaurant@demo.tomato.live | DemoPass123! |
| Rider | rider@demo.tomato.live | DemoPass123! |

These accounts exist on the live deployment only. For local runs, register your own with `POST /api/auth/register`.

`POST /api/eval/actors` also creates test users with tokens.

## Endpoints

| Endpoint | Purpose |
|---|---|
| `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me` | Accounts |
| `POST /api/orders` | Create an order (`Idempotency-Key` header) |
| `GET /api/orders/:id` | Read an order |
| `POST /api/orders/:id/status` | Change status |
| `GET /api/orders/:id/track` | Live updates (Server-Sent Events) |
| `POST /api/riders/:id/location` | Rider position, every 5 seconds |
| `GET /api/riders/:id/offers` | Open offers |
| `POST /api/riders/:id/offers/:offerId/accept` | Accept within 30 seconds |
| `POST /api/payments/webhook` | Signed payment event |
| `POST /api/support/ask` | AI support |
| `GET /api/admin/delays` | Late orders and reasons (admin) |
| `POST /api/eval/actors` | Test users, only when `EVAL_HOOKS_ENABLED=true` |

Errors use `{"error": {"code": "...", "message": "..."}}`.

## Trying the flow

With the app running locally, in PowerShell:

```powershell
$env:PAYMENT_WEBHOOK_SECRET="<the secret the app uses>"
.\scripts\demo.ps1      # one order from creation to delivery, with live tracking
.\scripts\pay.ps1 -OrderId "<id>" -Amount 500   # one signed payment
```

## Tests and simulator

```bash
docker compose up -d
./mvnw test                      # includes the dispatch race tests
java scripts/Simulator.java      # 300 orders, 100 moving riders; app must be running
```

## Feature status

| Requirement | Status | How it was checked |
|---|---|---|
| M1 Auth, roles, validation, one error format | Built | Manual tests, unit test |
| M2 State machine, idempotent order creation | Built | Manual tests, unit test, simulator |
| M3 Rider locations, offline after 60 seconds | Built | Manual tests, simulator |
| M4 Dispatch with 30 second accept window | Built | Race tests, simulator |
| M5 Live tracking with ETA | Built | Demo script, ETA unit test |
| M6 Signed, idempotent payment webhook | Built | Unit test, simulator |
| M7 AI support and delay reasons | Built | Manual test, unit test |
| G1 Integration tests for dispatch races | Built | `./mvnw test` passed locally |
| G2 Simulator: 300 orders, 100 riders | Built | Passed locally |
| Bonus: rate limiting on login and AI support | Built | Manual test on live |
| Bonus: batching, surge-aware assignment | Not built | |

The checks above were run on a development laptop. The order flow from creation to delivery
(payment, dispatch and accept included) was also run on the live link.

## AI Usage Log

I used Claude as a development partner throughout the project to accelerate implementation, explore design approaches, generate initial implementations, and troubleshoot issues.

### My role

- Set up and configured the development environment
- Defined the required features based on the problem statement
- Reviewed and validated generated implementations against the requirements
- Ran features through Swagger, API scripts, and integration tests
- Investigated errors, applied fixes, and retested affected flows
- Ran concurrency/race-condition tests and the order simulator
- Verified dispatch, idempotency, payment, location, tracking, and AI-support flows
- Deployed the application on Render and configured the required environment variables
- Managed Git commits, pushes, and deployment iterations
- Verified the final live deployment

### Claude's role

- Assisted with application code, tests, scripts, and configuration
- Suggested architecture and implementation approaches
- Assisted with debugging and troubleshooting
- Helped identify edge cases and concurrency scenarios
- Assisted with deployment guidance and documentation

AI-generated implementations were reviewed and tested before being integrated into the project. I focused on understanding the important code paths, design decisions, concurrency controls, and failure scenarios rather than treating the generated code as a black box.

### Runtime AI Support

The `/api/support/ask` feature uses `openai/gpt-oss-20b` through Groq at runtime. The model receives order information through application tools, while order status and delay information are grounded in the application's data.
