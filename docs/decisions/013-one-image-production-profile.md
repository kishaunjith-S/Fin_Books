# 013: One Docker image, a production profile, and tests on their own database

Date: 2026-12-24 · Status: Accepted

## Context
Phase 10 puts Fin_Books on a public host (option A: a container host plus a managed PostgreSQL). Until now the app ran only as two development servers, Vite on 5173 forwarding `/api` to Spring Boot on 8080. The tests also used the development database.

## Decision
- **One image holds everything** (`Dockerfile` at the root, three stages):
  1. Node builds the React app.
  2. Maven builds the jar with `frontend/dist` copied into `classpath:/static/`.
  3. A Java 21 runtime image runs the jar as a non-root user.

  Spring Boot serves the pages and `/api` from the same address, so there is no CORS, the refresh cookie stays same-site, and there is one service to deploy. A separate Nginx container was considered; it is the classic setup, but it means two services and a proxy or CORS, for no gain at this size.
- **Pages that aren't files** (`/invoices/12`, drawn by React Router) get `index.html` (`FrontendConfig`). Missing `/api`, `/actuator` and `/assets` paths stay real 404s.
- **Caching:** hashed files in `/assets` are cached for a year (`immutable`); `index.html` is `no-cache`, so a new release is picked up at once.
- **Security rules:** every `/api` URL keeps its rule. `/actuator/health/**` is public with no details, and every other actuator path is refused. Any other GET is open, which only reaches the app's files.
- **A `prod` profile** (`application-prod.properties`), switched on by the image:
  - `X-Forwarded-*` headers from the host's proxy are trusted
  - graceful shutdown
  - a small connection pool (`DB_POOL_SIZE`, default 5, for free database plans)
  - one JSON object per log line (ECS)

  Settings that hold everywhere are in `application.properties`:
  - `PORT` (hosts set it) and `DB_URL` (a managed database's single URL)
  - gzip for JSON, HTML, CSS and JS
  - Actuator liveness and readiness (readiness includes the database)
- **Request ids:** each request gets an id (`RequestIdFilter`). It goes into every log line of that request and back in `X-Request-Id`. A proxy's id is kept only if it is 8 to 64 letters, digits or dashes, so the header cannot be used to inject fake log lines.
- **Tests get their own PostgreSQL** by default: Testcontainers, through a `jdbc:tc:` URL that surefire sets. One container runs for the whole test run. CI no longer needs a database service. Without Docker, `mvnw test -P dev-db` uses the development database as before. The JWT key for tests is a test-only placeholder in `pom.xml`, so no real secret is needed to run them.
- **CI** builds the image after the three check jobs pass. It is not pushed anywhere yet: publishing and deploying come in 10c.

## Consequences
- What runs on the host is exactly what CI built, and it can be tried on a laptop with `docker compose --env-file backend/.env up --build`.
- Running the tests now needs Docker (or `-P dev-db`).
- The jar built by `mvnw package` on a laptop has no pages in it; only the Dockerfile copies them in.
- Logs in production are JSON, harder to read by eye but searchable by the host.
