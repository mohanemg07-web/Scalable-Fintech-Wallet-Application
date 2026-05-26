# Scalable Fintech Wallet Application

![Java](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-18-61DAFB?logo=react&logoColor=black)
![Redux Toolkit](https://img.shields.io/badge/Redux%20Toolkit-2-764ABC?logo=redux&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-Upstash-DC382D?logo=redis&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![OpenAI](https://img.shields.io/badge/OpenAI-gpt--4o--mini-412991?logo=openai&logoColor=white)

A production-shaped P2P wallet: ACID double-entry ledger, real-time fraud detection, GPT-4o-mini NLP search, multi-currency transfers, PDF receipts, email notifications, and a React Native companion app — all wired into a four-job GitHub Actions pipeline.

---

## Features

- **Double-entry PostgreSQL ledger** with ACID compliance, pessimistic ID-ordered row locks, `@Version` optimistic locking, and a `TransactionTemplate`-driven retry loop (3 attempts).
- **P2P transfers** with race-condition prevention under concurrent load — verified by a Testcontainers integration test that runs 10 parallel transfers and asserts `Σ DEBIT == Σ CREDIT`.
- **Real-time fraud detection** with three velocity rules (amount > 10× 30-day average, > 5 sends/60 s, > 3 receives/600 s) over Upstash Redis ZSET sliding windows, target latency < 50 ms.
- **GPT-4o-mini NLP transaction search** — plain-English queries parsed into JPA `Specification` filters, with parsed-filter chips on the UI and 5 s timeout + keyword fallback.
- **GPT-4o-mini plain-English fraud explanations** — flagged transactions get a non-technical reason stored in the DB, with the raw rule text as a fallback.
- **Email notifications on every transfer** via Gmail SMTP — sender and receiver each get an HTML receipt, sent async via `@Async` and `afterCommit`.
- **PDF receipt export** per transaction — generated server-side with iText 7, downloads as `receipt-{id}.pdf` from a single button.
- **Multi-currency support** (USD, EUR, GBP, INR, JPY, AUD, CAD) — live rates from open.er-api.com cached in Redis for 1 h, with on-the-fly conversion at transfer time and a live "you send → debited" preview on the Send Money screen.
- **React Native mobile app** (Expo) sharing the same backend API, with Login, Dashboard (pull-to-refresh), Send Money, History with NLP search, and Transaction Detail with receipt download.
- **CI/CD pipeline** — GitHub Actions runs backend tests + frontend build in parallel, then builds and pushes Docker images to GHCR, then SSH-deploys to a host and health-checks `/actuator/health`. Dependabot keeps Maven, npm, and Actions dependencies fresh weekly.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Frontend (web) | React 18, Redux Toolkit, React Router 6, Vite |
| Mobile | React Native (Expo SDK 51), React Navigation, expo-secure-store |
| Backend | Spring Boot 3.3 (Java 17 runtime, targeting 21 in CI), Spring Security, Spring Data JPA |
| Database | Neon PostgreSQL 16 + Flyway migrations |
| Cache | Upstash Redis (REST API) |
| Messaging | Upstash QStash (HTTP webhook fan-out) |
| AI | OpenAI `gpt-4o-mini` (NLP search + fraud explanations) |
| Email | Spring Mail (Gmail SMTP, STARTTLS) |
| PDF | iText 7 |
| DevOps | Docker + Docker Compose, GitHub Actions, Dependabot, GHCR |

---

## Architecture

```
                                                       ┌────────────────────┐
   ┌─────────────┐   JWT     ┌──────────────────┐      │  Neon PostgreSQL    │
   │  React SPA  ├──────────▶│  Spring Boot API │◀────▶│ users / accounts /  │
   │  (Redux)    │           │                  │      │ transactions /      │
   └─────────────┘           │                  │      │ ledger_entries      │
   ┌─────────────┐           │  TransferService │      └────────────────────┘
   │ React Native├──────────▶│  (pessimistic    │
   │   (Expo)    │           │   row lock +     │
   └─────────────┘           │   @Version       │      ┌────────────────────┐
                             │   retry x 3)     │─────▶│ Upstash Redis REST │
                             │                  │      │  balance cache     │
                             │                  │      │  sliding windows   │
                             │                  │      │  rate cache 1h     │
                             │  @Async after    │      └────────────────────┘
                             │  commit  ─────────────▶ ┌────────────────────┐
                             │                  │      │ Upstash QStash     │
                             │                  │      │  /v2/publish/<url> │
                             │                  │      └─────────┬──────────┘
                             │                  │ HTTP POST      │
                             │  FraudDetection  │◀───────────────┘
                             │  (@RestController│     /internal/fraud-webhook
                             │   webhook)       │     (verifies Upstash-Signature)
                             │                  │
                             │  FraudExplainer  │─────▶ OpenAI gpt-4o-mini
                             │  SearchService   │       (5s timeout, fallback)
                             │                  │
                             │  EmailService    │─────▶ Gmail SMTP (STARTTLS)
                             │  PdfExportService│─────▶ iText 7 → application/pdf
                             │  CurrencyConv.   │─────▶ open.er-api.com
                             └──────────────────┘
```

---

## Local Setup

### Prerequisites

- Java 17+ and Maven 3.9+
- Node 20+
- Docker Desktop
- Free accounts on: [Neon](https://neon.tech) (Postgres), [Upstash](https://upstash.com) (Redis + QStash), [OpenAI](https://platform.openai.com), [Google Cloud Console](https://console.cloud.google.com) (OAuth2 + Gmail App Password)

### 1. Clone and configure

```bash
git clone <repo-url>
cd fintech-wallet
cp .env.example .env
# edit .env — see "Environment Variables" below
```

### 2. Run with Docker

```bash
docker compose up --build
```

- Backend: http://localhost:8080
- Frontend: http://localhost:5173

### 3. Run without Docker (dev mode)

```bash
# backend (terminal 1)
cd backend && mvn spring-boot:run

# frontend (terminal 2)
cd frontend && npm install && npm run dev

# mobile (terminal 3, optional)
cd mobile && npm install && npm run web    # serves at http://localhost:8081
```

### 4. Tests

```bash
cd backend && mvn clean verify
```

The Testcontainers-backed `TransferServiceIntegrationTest` spins up Postgres and fires 10 concurrent transfers to verify optimistic-locking + ledger-balance invariants.

---

## Environment Variables

| Variable | Purpose |
|---|---|
| `NEON_DATABASE_URL` | JDBC URL — `jdbc:postgresql://host/db?user=...&password=...&sslmode=require` |
| `UPSTASH_REDIS_URL` | Upstash Redis REST endpoint |
| `UPSTASH_REDIS_TOKEN` | Upstash Redis REST bearer token |
| `UPSTASH_QSTASH_TOKEN` | QStash REST API bearer token |
| `UPSTASH_QSTASH_DESTINATION_URL` | Public URL of `/internal/fraud-webhook` (use ngrok locally) |
| `UPSTASH_QSTASH_CURRENT_SIGNING_KEY` | (optional) HS256 key for `Upstash-Signature` verification |
| `UPSTASH_QSTASH_NEXT_SIGNING_KEY` | (optional) Rotation key for `Upstash-Signature` verification |
| `OPENAI_API_KEY` | OpenAI API key with access to `gpt-4o-mini` |
| `JWT_SECRET` | HS256 signing secret (≥ 32 chars) |
| `GOOGLE_CLIENT_ID` | Google OAuth2 client id (redirect URI `http://localhost:8080/login/oauth2/code/google`) |
| `GOOGLE_CLIENT_SECRET` | Google OAuth2 client secret |
| `MAIL_HOST` | SMTP host (e.g. `smtp.gmail.com`) |
| `MAIL_PORT` | SMTP port (`587` for STARTTLS) |
| `MAIL_USERNAME` | SMTP username (your Gmail address) |
| `MAIL_PASSWORD` | Gmail App Password (16 chars). Generate at myaccount.google.com → Security → 2-Step Verification → App Passwords. |
| `VITE_API_BASE_URL` | (optional) Override the backend URL the web app talks to |
| `GHCR_TOKEN` | (GitHub Actions secret) PAT with `write:packages` scope |
| `DEPLOY_HOST` | (GitHub Actions secret) SSH host for production deploy |
| `DEPLOY_USER` | (GitHub Actions secret) SSH user |
| `DEPLOY_KEY` | (GitHub Actions secret) Private key contents |

All third-party services degrade gracefully when unconfigured: Redis → cache bypass, QStash → in-process dispatch, OpenAI → keyword fallback, SMTP → silent no-op.

---

## API Endpoints

| Method | Path | Auth | Purpose |
|---|---|---|---|
| POST | `/auth/register` | public | Create user, returns JWT pair |
| POST | `/auth/login` | public | Email + password → JWT pair |
| GET  | `/auth/refresh` | refresh token | Mint a new access token |
| GET  | `/oauth2/authorization/google` | public | Begin Google OAuth2 |
| GET  | `/api/accounts/me` | JWT | Account row for current user |
| GET  | `/api/accounts/me/balance` | JWT | Balance (Redis cache, TTL 5 s) |
| POST | `/api/transfers` | JWT | Initiate P2P transfer (optional `currency` field) |
| GET  | `/api/transactions` | JWT | Paginated transactions for the current user |
| GET  | `/api/transactions/{id}` | JWT | Detail + both ledger entries |
| GET  | `/api/transactions/search?q=...` | JWT | NLP-driven search |
| POST | `/api/transactions/{id}/resend-receipt` | JWT | Re-queue receipt emails |
| GET  | `/api/transactions/{id}/export` | JWT | PDF receipt download |
| GET  | `/api/exchange-rates` | JWT | `{base, supported, rates}` |
| GET  | `/api/admin/flagged` | JWT + ROLE_ADMIN | List flagged transactions |
| POST | `/api/admin/transactions/{id}/review` | JWT + ROLE_ADMIN | Mark reviewed |
| GET  | `/api/admin/metrics/fraud-response-rate` | JWT + ROLE_ADMIN | Reviewed / flagged ratio |
| POST | `/internal/fraud-webhook` | QStash signature | QStash → fraud evaluation entrypoint |

---

## Running the App

```bash
# backend + web frontend
docker compose up --build

# mobile app (web target) — runs locally without a Docker image
cd mobile && npm install && npm run web    # → http://localhost:8081

# mobile app (Docker, opt-in via profile)
docker compose --profile mobile up mobile  # Expo dev server with tunnel
```

URLs once running:
- Web app: http://localhost:5173
- Backend API: http://localhost:8080
- Mobile web target: http://localhost:8081

---

## CI/CD

`.github/workflows/ci.yml` defines a four-job pipeline (triggered on push to `main` and on PR to `main`):

| # | Job | Depends on | What it does |
|---|---|---|---|
| 1 | `backend-test` | — | Java 21 + Maven cache → `mvn -B clean verify` (runs `TransferServiceIntegrationTest` via Testcontainers) → uploads surefire reports |
| 2 | `frontend-build` | — | Node 20 + npm cache → `npm ci` → `npm run build` → uploads `dist/` |
| 3 | `docker-build` | 1, 2 | Buildx → builds backend + frontend images → on `main`, logs into GHCR and pushes `:sha` + `:latest` |
| 4 | `deploy` | 3 (main only) | SSHes into `DEPLOY_HOST` → `docker compose pull && up -d` → polls `/actuator/health` for `{"status":"UP"}` up to 60 s |

A second workflow [`.github/workflows/pr-checks.yml`](./.github/workflows/pr-checks.yml) runs backend compile + frontend build on every PR and comments `✅/❌` per gate. [`.github/dependabot.yml`](./.github/dependabot.yml) checks Maven (`/backend`), npm (`/frontend`, `/mobile`), and GitHub Actions dependencies weekly.
