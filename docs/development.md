# Developer guide

How to run, test and build Fin_Books on your own machine. For the product overview see the [README](../README.md); to put it online see [deployment.md](deployment.md).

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

Open the app and choose **Create an account**: this makes a new, empty organization with you as its admin. To work with the sample data from earlier phases (Demo Company) instead, run the dev-only script [docs/setup/join-demo-company.sql](setup/join-demo-company.sql) after signing up (instructions inside), then log in again.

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

## Running the frontend

Requirements: Node.js 20 or newer. Run npm commands from inside `frontend\`:

```powershell
cd frontend
npm install
npm run dev
```

Tests: `npm test` (Vitest, no backend needed: the API is mocked). Lint: `npm run lint`.

Open http://localhost:5173. Start the backend first: the screens load their data from it. During development Vite forwards every `/api/...` request to Spring Boot on port 8080 (see `frontend/vite.config.js`).

## Running the production image

The same image a host runs: the React app and the API in one container (`Dockerfile`), with its own PostgreSQL (`docker-compose.yml`). Docker Desktop must be running. From the repository root:

```powershell
docker compose --env-file backend/.env up --build
```

Open http://localhost:8080. `--env-file` reads `DB_PASSWORD` and `JWT_SECRET` from your `backend\.env`; nothing secret is written in the compose file. `docker compose down -v` removes the image's database (your development database is not touched). Health checks: `/actuator/health/liveness` and `/actuator/health/readiness`.

## Continuous integration

Every push to `main` and every pull request runs [.github/workflows/ci.yml](../.github/workflows/ci.yml) on GitHub Actions, in three parallel jobs, then a fourth:

- **No secrets committed:** fails if any `.env` file (other than `.env.example`) is tracked by git.
- **Backend:** Java 21; `./mvnw test` starts a throwaway PostgreSQL 18 with Testcontainers, Flyway builds the schema from V1, and every test runs.
- **Frontend:** `npm ci`, then lint, tests and a production build.
- **Docker image builds:** once the three pass, the production image is built (not published yet).

The results show as ✓ or ✗ next to each commit on GitHub, and the badge in the README shows the latest run on `main`. Render deploys each push to `main` once all of these checks pass ([docs/deployment.md](deployment.md)).
