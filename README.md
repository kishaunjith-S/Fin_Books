# Fin_Books

[![CI](https://github.com/kishaunjith-S/Fin_Books/actions/workflows/ci.yml/badge.svg)](https://github.com/kishaunjith-S/Fin_Books/actions/workflows/ci.yml)

A full-stack accounting and financial management app inspired by Zoho Books, built to learn Spring Boot and React properly: invoicing with GST, payments, expenses, reports and, later, double-entry bookkeeping.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2, Maven |
| Database | PostgreSQL 18, Spring Data JPA (Hibernate), Flyway |
| Frontend | React 19, Vite, React Router, Tailwind CSS, Axios |

The backend is a **modular monolith**: one deployable application, split into feature modules (`customer`, `invoice`, `payment`, ...) under `com.finbooks`.

## Repository layout

```
Fin_Books/
├── backend/            Spring Boot API (com.finbooks)
├── frontend/           React app (Vite)
├── docs/               Architecture, database design, decisions and progress
├── Dockerfile          the production image: React app + API in one container
├── render.yaml         how Render runs that image (free plan, deploys after CI passes)
└── docker-compose.yml  runs that image with its own PostgreSQL, to try it locally
```

- [PROJECT_GUIDELINES.md](PROJECT_GUIDELINES.md): the rules this codebase follows
- [docs/architecture.md](docs/architecture.md): how the pieces fit together
- [docs/database-design.md](docs/database-design.md): schema conventions and planned tables
- [docs/decisions/](docs/decisions/): why the big choices were made
- [docs/progress.md](docs/progress.md): what is done and what is next

## Running the backend

Requirements: Java 21 and PostgreSQL 18. Maven is downloaded by the included wrapper.

### One-time database setup

1. Create the app's database user and database (asks for the `postgres` password, then a new password for `finbooks_app`):

   ```powershell
   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -f docs\setup\create-database.sql
   ```

2. Save that `finbooks_app` password in `backend\.env` (Git ignores this file):

   ```powershell
   powershell -ExecutionPolicy Bypass -File docs\setup\set-db-password.ps1
   ```

   `backend\.env.example` lists every setting the app reads.

3. Make your own key for signing login tokens and add it to `backend\.env` as `JWT_SECRET=...`. This prints 48 random bytes as Base64:

   ```powershell
   $b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
   ```

   Keep it private: anyone with it could log in as anyone. The backend will not start without it.

### Logging in

Open the app and choose **Create an account**: this makes a new, empty organization with you as its admin. To work with the sample data from earlier phases (Demo Company) instead, run the dev-only script [docs/setup/join-demo-company.sql](docs/setup/join-demo-company.sql) after signing up (instructions inside), then log in again.

### Start it

Run Maven commands from inside `backend\`:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Then check it is up:

```powershell
curl.exe http://localhost:8080/api/health
```

Expected response:

```json
{"status":"UP","application":"fin-books","timestamp":"..."}
```

Run the tests. By default they start their own throwaway PostgreSQL in Docker (Testcontainers), so Docker Desktop must be running; nothing touches your development database:

```powershell
cd backend
.\mvnw.cmd test
```

Without Docker, run them against the development database instead (they clean up after themselves):

```powershell
.\mvnw.cmd test -P dev-db
```

## Running the production image

The same image a host runs: the React app and the API in one container (`Dockerfile`), with its own PostgreSQL (`docker-compose.yml`). Docker Desktop must be running. From the repository root:

```powershell
docker compose --env-file backend/.env up --build
```

Open http://localhost:8080. `--env-file` reads `DB_PASSWORD` and `JWT_SECRET` from your `backend\.env`; nothing secret is written in the compose file. `docker compose down -v` removes the image's database (your development database is not touched). Health checks: `/actuator/health/liveness` and `/actuator/health/readiness`.

## Deploying

Fin_Books deploys for free to Render (the app) and Neon (PostgreSQL): It runs at **https://fin-books.onrender.com**; [docs/deployment.md](docs/deployment.md) has the steps. On the free plan a sleeping app takes about 2 minutes to wake.

## Running the frontend

Requirements: Node.js 20 or newer. Run npm commands from inside `frontend\`:

```powershell
cd frontend
npm install
npm run dev
```

Tests: `npm test` (Vitest, no backend needed: the API is mocked). Lint: `npm run lint`.

Open http://localhost:5173. Start the backend first: the screens load their data from it. During development Vite forwards every `/api/...` request to Spring Boot on port 8080 (see `frontend/vite.config.js`).

## Continuous integration

Every push to `main` and every pull request runs [.github/workflows/ci.yml](.github/workflows/ci.yml) on GitHub Actions, in three parallel jobs, then a fourth:

- **No secrets committed:** fails if any `.env` file (other than `.env.example`) is tracked by git.
- **Backend:** Java 21; `./mvnw test` starts a throwaway PostgreSQL 18 with Testcontainers, Flyway builds the schema from V1, and every test runs.
- **Frontend:** `npm ci`, then lint, tests and a production build.
- **Docker image builds:** once the three pass, the production image is built (not published yet).

The results show as ✓ or ✗ next to each commit on GitHub, and the badge above shows the latest run on `main`. Render deploys each push to `main` once all of these checks pass ([docs/deployment.md](docs/deployment.md)).

## Status

Phases 1–4 done: foundation, Spring Boot fundamentals, organization/customer/vendor APIs, and the React app (layout, customer and vendor screens, tests). Phase 5 (invoicing) done: items, the invoice API (drafts with GST, issue with consecutive numbers, void), GST rules (no GST without a GSTIN, GSTIN must match its state), the invoice screens (list, draft editor with live totals, issue, void) and PDF download (amount in words, Indian ₹ grouping). Phase 6 (payments and expenses) done: payments received (one payment split across invoices, balances and statuses kept in step, delete to undo) and expenses (categories, GST worked out by the backend, only GST-registered vendors charge it). Phase 7a (authentication) done: sign-up and login, short-lived JWT access tokens with rotating refresh tokens, and every API call limited to the logged-in user's organization. Phase 7b done: invitation links, roles (admin, accountant, viewer) checked on every request, a team page and an organization switcher. Phase 8 done: a dashboard (receivables, overdue, this month's figures, profit for the financial year, a 12-month chart) and reports (profit and loss, receivables aging, sales by customer and by item, GST summary) with CSV export. Phase 9 done: a double-entry ledger that invoices, payments and expenses post to automatically, manual journals (opening balances, owner's capital, loans), a chart of accounts you can add to, account ledgers, and a trial balance, profit and loss and balance sheet read from the ledger. Phase 10a done: one Docker image serving the app and API, a production profile with health checks and JSON logs, and tests on their own PostgreSQL. Phase 10b done: rate limits on login and sign-up, browser security headers, an audit log with an Activity page for admins, and a nightly clean-up. Phase 10c: a free deployment on Render and Neon ([docs/deployment.md](docs/deployment.md)), with faster starts on a small machine. Next: 10d (performance). Details in [docs/progress.md](docs/progress.md).
