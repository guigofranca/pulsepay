# PulsePay 

A full-stack **digital wallet / payments** application. Users can register, deposit and
withdraw funds, and send peer-to-peer transfers — with the financial correctness
guarantees you'd expect from a real payments system: ACID transactions, concurrency-safe
balances, and idempotent money movements.

> **Stack:** Java 21 · Spring Boot 3 · PostgreSQL 16 · Next.js 14 · TypeScript · Docker

---

## Architecture

A monorepo with three containerised services orchestrated by Docker Compose.

```mermaid
flowchart LR
    subgraph Browser
        U[User]
    end

    subgraph web["web — Next.js 14 + TypeScript :3000"]
        UI[App Router pages<br/>Tailwind UI]
    end

    subgraph api["api — Spring Boot 3 :8080"]
        C[Controllers] --> S[Services]
        S --> R[JPA Repositories]
        SEC[JWT Security Filter]
    end

    subgraph db["db — PostgreSQL 16 :5432"]
        T[(users · accounts<br/>transactions<br/>idempotency_keys)]
    end

    U --> UI
    UI -- "REST + JWT (Bearer)" --> C
    R -- "JDBC" --> T
    api -- "Flyway migrations on startup" --> T
```

### Layered design (api)

```
controller  →  service  →  repository  →  entity        (request/response DTOs at the edge)
     │            │                            │
   dto/        business &                   JPA + SQL
  mapper    transaction logic          (Flyway-managed schema)
```

---

## Tech stack

| Layer        | Technology                                                                 |
|--------------|----------------------------------------------------------------------------|
| **Backend**  | Java 21, Spring Boot 3.3, Spring Web, Spring Data JPA, Spring Security (JWT), Spring Validation, Lombok |
| **Database** | PostgreSQL 16, Flyway migrations                                           |
| **Docs**     | springdoc-openapi (Swagger UI)                                            |
| **Testing**  | JUnit 5, Testcontainers (real PostgreSQL), Spring Boot Test               |
| **Frontend** | Next.js 14 (App Router), TypeScript, Tailwind CSS, Axios                   |
| **DevEx**    | Docker & Docker Compose, GitHub Actions CI                                |

---

## Running it — one command

**Prerequisites:** Docker + Docker Compose.

```bash
git clone <this-repo> pulsepay && cd pulsepay
cp .env.example .env        # optional — sensible defaults are baked in
docker compose up --build
```

Then open:

| Service          | URL                                             |
|------------------|-------------------------------------------------|
| Web app          | http://localhost:3000                           |
| API              | http://localhost:8080                           |
| **Swagger UI**   | http://localhost:8080/swagger-ui.html           |
| OpenAPI JSON     | http://localhost:8080/v3/api-docs               |
| Health check     | http://localhost:8080/actuator/health           |

Startup order is handled automatically: the API waits for PostgreSQL to be **healthy**
(via a Compose healthcheck) before booting and running Flyway migrations; the web app
waits for the API.

> ⚠️ Set a strong `JWT_SECRET` (≥ 32 bytes) in `.env` before any real deployment.
> Generate one with `openssl rand -base64 48`.

---

## API reference

Base URL: `http://localhost:8080`. All money endpoints require a
`Authorization: Bearer <token>` header obtained from `/auth/login`.

| Method | Endpoint                  | Auth | Description                                   |
|--------|---------------------------|:----:|-----------------------------------------------|
| POST   | `/auth/register`          |  —   | Create a user **and** open their account      |
| POST   | `/auth/login`             |  —   | Authenticate, returns a JWT                    |
| GET    | `/accounts/me`            |  ✔   | Current user's account & balance               |
| POST   | `/transactions/deposit`   |  ✔   | Deposit into own account                       |
| POST   | `/transactions/withdraw`  |  ✔   | Withdraw from own account                      |
| POST   | `/transactions/transfer`  |  ✔   | P2P transfer by recipient account number       |
| GET    | `/transactions`           |  ✔   | Paginated transaction history (newest first)   |

**Idempotency:** `deposit`, `withdraw` and `transfer` accept an optional
`Idempotency-Key` header. A repeated request with the same key **replays the stored
result** instead of moving money twice — the safe way to retry after a timeout.

### Quick walkthrough with `curl`

```bash
# 1. Register (returns a JWT + your new account number)
curl -s localhost:8080/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"alice@example.com","password":"password123","fullName":"Alice"}'

# 2. Save the token
TOKEN=$(curl -s localhost:8080/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"alice@example.com","password":"password123"}' | jq -r .token)

# 3. Deposit $100 (idempotent)
curl -s localhost:8080/transactions/deposit \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"amount":100.00,"description":"Payday"}'

# 4. Check your balance
curl -s localhost:8080/accounts/me -H "Authorization: Bearer $TOKEN"
```

### Error responses

All errors share a structured JSON shape and use meaningful status codes
(`400` validation, `401` unauthenticated, `404` not found, `409` conflict /
idempotency clash, `422` insufficient funds / business rule):

```json
{
  "timestamp": "2026-07-15T10:00:00Z",
  "status": 422,
  "error": "Unprocessable Entity",
  "message": "Insufficient funds for this transfer",
  "path": "/transactions/transfer",
  "fieldErrors": null
}
```

---

## Financial correctness

This is the heart of the project. Money movement is handled carefully:

- **ACID transactions** — every balance-changing operation runs inside a single
  `@Transactional` unit of work; a failure rolls the whole thing back.
- **No negative balances under concurrency** — accounts are loaded with a
  **pessimistic row lock** (`SELECT … FOR UPDATE`) so concurrent debits serialise
  instead of racing. A JPA `@Version` column adds optimistic-locking defence in depth,
  and a database `CHECK (balance >= 0)` constraint is the final backstop.
- **Deadlock-free transfers** — the two accounts in a transfer are always locked in a
  deterministic order (by id).
- **Idempotency** — the `Idempotency-Key` header is persisted with a hash of the request
  and the original response; retries replay that response, and a unique constraint on
  `(user_id, idempotency_key)` prevents double-spend even under a true race.
- **Exact money math** — balances and amounts are `NUMERIC(19,4)` / `BigDecimal`,
  never floating point.
- **Double-entry ledger** — a transfer records two rows (`TRANSFER_OUT` for the sender,
  `TRANSFER_IN` for the recipient).

### Database schema

```
users               accounts                    transactions
─────               ────────                    ────────────
id (PK)  ◄────┐     id (PK)                      id (PK)
email         └──   user_id (FK, unique)         account_id (FK)
password_hash       account_number (unique)      counterparty_account_id (FK)
full_name           balance  NUMERIC(19,4)        type   DEPOSIT|WITHDRAWAL|
created_at          currency                             TRANSFER_IN|TRANSFER_OUT
                    version  (optimistic lock)    amount NUMERIC(19,4)
                    created_at / updated_at       status PENDING|COMPLETED|FAILED
                                                  description
idempotency_keys                                  created_at
────────────────
id (PK) · user_id (FK) · idempotency_key
request_hash · response_status · response_body
UNIQUE (user_id, idempotency_key)
```

---

## Testing

Integration tests run against a **real PostgreSQL** started by Testcontainers, so
migrations, SQL constraints and locking all execute exactly as in production.

```bash
cd api
mvn verify        # requires a running Docker daemon
```

Coverage highlights (`TransferServiceIntegrationTest`):

- ✅ Transfer moves money and conserves the total
- ✅ **Insufficient funds** is rejected and leaves balances untouched
- ✅ Transfer to your own account is rejected
- ✅ **Concurrency:** 20 simultaneous transfers against a balance that only covers 10 —
  exactly 10 succeed, the account is never overdrawn, and money is conserved
- ✅ **Idempotency:** the same key applies a deposit once; different keys apply twice

---

## Project layout

```
pulsepay/
├── docker-compose.yml          # db + api + web, networked with healthchecks
├── .env.example
├── .github/workflows/ci.yml    # builds the API (+ tests) and the web app on every push
├── api/                        # Spring Boot service
│   ├── src/main/java/com/pulsepay/
│   │   ├── config/  security/  controller/  service/
│   │   ├── repository/  entity/  dto/  mapper/  exception/
│   │   ├── src/main/resources/application.yml
│   │   └── src/main/resources/db/migration/   # Flyway
│   └── src/test/java/com/pulsepay/            # Testcontainers integration tests
└── web/                        # Next.js 14 frontend
    └── src/app/{login,register,dashboard,transfer,transactions}
```

---

## Configuration

Both services are configured entirely through environment variables (12-factor).
See [`.env.example`](.env.example), [`api/.env.example`](api/.env.example) and
[`web/.env.example`](web/.env.example).

| Variable                   | Service | Default                  | Purpose                          |
|----------------------------|---------|--------------------------|----------------------------------|
| `POSTGRES_DB/USER/PASSWORD`| db/api  | `pulsepay`               | Database credentials             |
| `JWT_SECRET`               | api     | *(dev placeholder)*      | HS256 signing key (≥ 32 bytes)   |
| `JWT_EXPIRATION_MS`        | api     | `86400000` (24h)         | Token lifetime                   |
| `CORS_ALLOWED_ORIGINS`     | api     | `http://localhost:3000`  | Allowed browser origins          |
| `NEXT_PUBLIC_API_BASE_URL` | web     | `http://localhost:8080`  | API base URL used by the browser |
