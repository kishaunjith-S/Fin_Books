# Fin_Books Project Guidelines

The rules this codebase follows. Architecture details are in [docs/architecture.md](docs/architecture.md); the reasons behind big choices are in [docs/decisions/](docs/decisions/).

## 1. How work is done

- Build part by part: one small, clearly defined task at a time. A module is finished only when it is implemented, tested and reviewed.
- Every change is explained: what, why, files created and modified, how it runs, how to test it, and its impact.
- Order within a backend feature: requirements → database design → migration → entity → repository → service → controller → tests → review.
- Never move to the next module before the current one works and is understood.
- Advanced accounting (Phase 9) only after invoicing, payments and expenses work correctly.

## 2. Backend (Java / Spring Boot)

- Java 21, Spring Boot 4.2, Maven. Packages under `com.finbooks`, one package per feature module. No underscores in package or class names.
- **Constructor injection only**, with `final` fields. No field injection (`@Autowired` on fields).
- **No Lombok** for now: constructors, getters and setters are written by hand.
- **DTOs at the API boundary.** Requests and responses are DTOs (Java records where possible). JPA entities are never returned from controllers.
- **Layers:** controllers handle HTTP; services hold business rules and `@Transactional` boundaries; repositories only access data.
- A module uses another module through its service, never its repository.
- Validate input with Bean Validation (`@Valid`, `@NotBlank`, ...) and again in services for business rules.
- Errors go through `common/exception/GlobalExceptionHandler` and use RFC 9457 Problem Details (`title`, `status`, `detail`, plus `fieldErrors` for validation) with meaningful status codes (400, 401, 403, 404, 409, 500). Throw `ResourceNotFoundException` or `ConflictException` from services instead of building error responses in controllers. Stack traces are never sent to clients.
- List endpoints support pagination and sorting and return `common/response/PageResponse`. Sorting is limited to a whitelist of fields (anything else → 400), and page size is capped at 100.
- Every repository lookup of business data includes the organization (`findByIdAndOrganizationId`). A record from another organization is reported as 404, never 403.
- Do not add a dependency without explaining why it is needed.

## 3. Money and accounting

- **`BigDecimal` for every monetary value.** Never `float` or `double`. Database type `NUMERIC(15,2)`.
- Always state the rounding mode explicitly (e.g. `RoundingMode.HALF_UP`) and the scale.
- The backend calculates every total, tax and balance. Totals sent by the client are ignored.
- Financial records are voided or reversed, not deleted.
- Edge cases that always need tests: GST rounding, partial payments, duplicate payments, overpayments, status transitions, concurrent updates, rollback.

## 4. Security

- The organization is determined by the backend (the authenticated user), never by an ID supplied in the request.
- Every query on business data filters by `organization_id`.
- Secrets (database password, JWT secret) live in `backend/.env` or environment variables, never in Git. `.env.example` lists the keys with fake values.
- The app connects to PostgreSQL as `finbooks_app`, not as a superuser.

## 5. Database

- Design tables in [docs/database-design.md](docs/database-design.md) before writing entities.
- Every schema change is a Flyway migration (`V<n>__<description>.sql`). Never edit an applied migration.
- Hibernate runs with `ddl-auto=validate`.
- Use real constraints: primary keys, foreign keys, `NOT NULL`, `UNIQUE`, `CHECK`.

## 6. Frontend (React)

- React + Vite + JavaScript. Tailwind CSS, React Router and Recharts are added when first needed.
- Screens organized by feature (`src/pages/<feature>/`), API calls in `src/api/<module>.js`, shared UI in `src/components/`, shared logic in `src/hooks/`.
- All backend calls go through `src/api/client.js` with relative `/api` URLs.
- No hardcoded data in place of real backend integration.
- Frontend validation is for user experience; the backend remains the authority.

## 7. Testing

- Backend: JUnit 5 and Mockito for service tests; controller tests; repository integration tests; security tests from Phase 7.
- Frontend: Vitest + React Testing Library. Mock the `api/` module (never real HTTP), query by role and label as a user would, and test shared hooks through a page that uses them.
- Each test should state what behaviour it protects.

## 8. Git

- Conventional commit messages: `feat:`, `fix:`, `test:`, `refactor:`, `docs:`, `chore:`.
- One logical change per commit; explain what a commit contains before pushing.
- Never commit `.env`, credentials, `node_modules/`, `target/` or `dist/`.

## 9. Documentation

Keep these current when something changes:
- [README.md](README.md): what Fin_Books is and a quick start
- [docs/development.md](docs/development.md): setup, run and test instructions
- [docs/architecture.md](docs/architecture.md)
- [docs/database-design.md](docs/database-design.md)
- [docs/progress.md](docs/progress.md): progress tracker
- [docs/codebase-guide.md](docs/codebase-guide.md) and [AGENTS.md](AGENTS.md): where things live
- [docs/decisions/](docs/decisions/): one record per significant decision

## 10. Shortcuts

| Say | Get |
|---|---|
| `PROJECT RECAP` | current architecture, completed work, status, key decisions, known issues, exact next step |
| `INTERVIEW MODE` | interview questions on what has been built so far |
| `EXPLAIN THIS CODE` | a line-by-line or block-by-block explanation of the supplied code |
