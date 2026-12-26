# AGENTS.md

Instructions for coding agents (Claude Code, Codex, Copilot, Cursor and others) working on Fin_Books. Humans: the same material, in more detail, is in [docs/codebase-guide.md](docs/codebase-guide.md).

## What this project is

Fin_Books is a multi-tenant accounting app for small Indian businesses: customers, vendors, items, GST invoices with PDFs, payments, expenses, a double-entry ledger, manual journals, reports, teams with roles, and an audit log. It is live at https://fin-books.onrender.com (Render free plan + Neon PostgreSQL free plan).

- **Backend:** Java 21, Spring Boot 4.2, Maven, Spring Data JPA, PostgreSQL 18, Flyway, Spring Security (JWT access + refresh tokens), OpenPDF, Sentry. Tests: JUnit 5, Mockito, Testcontainers.
- **Frontend:** React 19, Vite 8, Tailwind CSS v4, React Router, Axios, Recharts. Tests: Vitest + React Testing Library. Lint: oxlint.
- **Shape:** a modular monolith ([ADR 001](docs/decisions/001-modular-monolith.md)). One Docker image serves the API and the built React app on one origin.

## Commands

Run backend commands from `backend/`, frontend commands from `frontend/`.

| Task | Command |
|---|---|
| Backend tests (needs Docker running) | `./mvnw test` (Windows: `.\mvnw.cmd test`) |
| One backend test class | `./mvnw test -Dtest=InvoiceServiceTest` |
| Backend tests without Docker | `./mvnw test -P dev-db` (uses the local DB in `backend/.env`) |
| Run the backend | `./mvnw spring-boot:run` (needs `backend/.env` with DB password and `JWT_SECRET`) |
| Frontend install | `npm ci` |
| Frontend tests | `npm test` (or `npx vitest run src/pages/invoices`) |
| Frontend lint | `npm run lint` |
| Frontend build | `npm run build` |
| Frontend dev server | `npm run dev` (port 5173, proxies `/api` to 8080) |
| Whole production image locally | `docker compose --env-file backend/.env up --build` (from repo root) |

Before you say a change is done, run the tests for the side you changed, and for the frontend also lint and build. CI (`.github/workflows/ci.yml`) runs all of them plus a Docker build, and Render deploys `main` only when CI and CodeQL pass.

The full backend suite takes a few minutes. While you iterate, run the affected test classes, then run everything once at the end.

## Where things are

```
backend/src/main/java/com/finbooks/<module>/   one package per module
backend/src/main/resources/db/migration/        Flyway migrations V1..V17
backend/src/test/java/com/finbooks/<module>/    tests mirror main
frontend/src/api/          one file per backend module; client.js = shared Axios instance
frontend/src/pages/<area>/ screens; tests next to them (*.test.jsx)
frontend/src/hooks/        usePagedList, useRecordForm, useInvoiceForm
frontend/src/components/   shared UI (layout/, form/, list/)
frontend/src/index.css     theme variables and shared classes
docs/                      architecture, database design, ADRs, deployment, progress
```

Modules: `organization`, `user`, `security`, `team`, `customer`, `vendor`, `item`, `invoice` (+ `invoice/pdf`), `payment`, `expense`, `tax`, `ledger`, `reports`, `audit`, `health`, `common`. `customer/` is the simplest complete example; copy its shape when adding a module.

Each module has: entity `Xxx`, `XxxRepository`, `XxxSpecifications` (list filters), `XxxRequest` / `XxxResponse` records, `XxxService`, `XxxController`.

For "where is the code for X?", use the lookup table in [docs/codebase-guide.md](docs/codebase-guide.md), section 3.

## Hard rules (do not break these)

These rules protect money and tenant data. A change that breaks one is wrong even if the tests pass.

1. **Tenant isolation.** The organization id comes only from `CurrentOrganizationProvider` (the logged-in user's token). Never read it from a request body, path or query parameter. Every repository method on business data takes the organization id (`findByIdAndOrganizationId`). A record from another organization is a **404**, never a 403.
2. **Money is `BigDecimal`.** Never `double` or `float`, in Java or in tests. Database type `NUMERIC(15,2)`. Always pass an explicit scale and `RoundingMode` (usually `HALF_UP`). In the frontend, money is sent to the API as a **string** (`"12.50"`), and any arithmetic is done in whole paise (integers).
3. **The backend calculates every total, tax and balance.** Ignore totals sent by the client. The invoice editor shows totals from `POST /api/invoices/preview`; do not add a second GST calculation in JavaScript.
4. **Schema changes are new Flyway migrations.** The next file is `V18__<description>.sql`. Never edit an applied migration (`V1`..`V17` have run on the live database). Hibernate runs with `ddl-auto=validate`, so entity and migration must match.
5. **Financial records are never hard-deleted or rewritten once issued.** Issued invoices are voided; ledger entries are corrected with reversing entries (`LedgerService.reverse` / `repost`). Only drafts may be deleted.
6. **A money movement and its ledger entry and audit event are saved in one transaction.** `LedgerService` and `AuditLog.record` use `Propagation.MANDATORY`: call them from inside the service's `@Transactional` method, never on their own.
7. **No secrets in Git.** Never commit `.env` files, passwords, JWT secrets, DSNs with keys or connection strings. Only `backend/.env.example` (fake values) is tracked. CI fails if a `.env` file is tracked. Check with `git status --short --untracked-files=all | grep -i '\.env'` before committing.
8. **No stack traces to clients.** Errors go through `common/exception/GlobalExceptionHandler` as RFC 9457 Problem Details. Throw `ResourceNotFoundException`, `ConflictException`, `BadRequestException` or `UnauthorizedException` from services; do not build error responses in controllers.

## Coding conventions

**Backend**
- Constructor injection with `final` fields. No `@Autowired` on fields. **No Lombok**: write constructors, getters and setters.
- Controllers take and return DTOs (records). Never return a JPA entity.
- Controllers handle HTTP only; business rules and `@Transactional` live in services; repositories only access data.
- A module uses another module through its **service**, never its repository.
- Validate with Bean Validation on request records (`@Valid`, `@NotBlank`...) and again in the service for business rules.
- List endpoints return `PageResponse`, cap page size at 100 and only sort by fields in the service's `SORTABLE_FIELDS` (anything else is a 400).
- "Today" is India's date: use `IndianDates.today(clock)` with the injected `Clock`, never `LocalDate.now()`. The server clock is UTC, and a plain `LocalDate.now()` is a day behind between 00:00 and 05:30 IST (this has caused a real bug).
- URL permissions live only in `SecurityConfig.apiSecurity`: GET is open to every member, writes need ADMIN or ACCOUNTANT, team/organization/audit need ADMIN. The first matching rule wins, so order matters.
- New user-visible actions that change data should record an `AuditLog` event (`AuditAction`, `AuditEntity`).
- Packages and classes: no underscores. Add a dependency only with a reason, and an ADR if it is significant.

**Frontend**
- Pages never call Axios directly; add a function to `src/api/<module>.js`, which uses `client.js` with relative `/api` URLs.
- List pages use `usePagedList` (filters and page live in the URL query string). Create/edit share one page using `useRecordForm` plus a `xxxForm.js` (empty values, validator, API mapping).
- Colours come only from theme tokens (`bg-surface`, `text-slate-*`, `border-slate-*`, `brand-*`) and the shared classes in `index.css` (`btn btn-primary`, `input`, `card`, `link`). No hex colours in components: light/dark mode and accents depend on it ([ADR 016](docs/decisions/016-themes-and-design-system.md)).
- Layouts must work at 375 px wide: hide secondary table columns with `max-md:hidden`, and check that the page does not scroll sideways.
- No inline `<script>` or inline event handler strings: the Content-Security-Policy blocks them.
- Show the backend's `fieldErrors` next to inputs and other Problem Details above the form (`api/errors.js`). Browser validation is for convenience; the backend is the authority.
- Use `utils/money.js` and `utils/dates.js` for formatting. Dates are ISO strings and must never be shifted by the browser's time zone.

## Tests

- Add or update tests for every behaviour you change. Each test name says what it protects (`todayInIndiaIsNotTheFutureEvenWhileTheServersDateIsStillYesterday`).
- Service tests: Mockito, a fixed `Clock`, and `CurrentOrganizationProvider` as a lambda (`() -> 1L`).
- Repository and controller tests run against a real PostgreSQL started by Testcontainers. Never point tests at the production database.
- End-to-end flows (`security/*FlowTest`, `*ConcurrencyTest`) use `security/TestAccounts` to create users and organizations.
- Frontend tests mock `src/api/*` (no real HTTP), query by role and label, and use `test/withAuth.jsx` and `test/renderWithRouter.jsx`.
- Always cover the accounting edge cases when you touch them: GST rounding, partial payments, overpayments, duplicate payments, status transitions, concurrent updates and rollback.

## Docs to update with a change

| If you change... | Update |
|---|---|
| a table | `docs/database-design.md` |
| module structure, request flow, frontend conventions | `docs/architecture.md` |
| setup or commands | `docs/development.md` |
| hosting, env vars, backups | `docs/deployment.md` |
| a significant technical choice | a new `docs/decisions/0NN-*.md` plus a row in `docs/decisions/README.md` |
| finished work, test counts, known issues | `docs/progress.md` |
| where things live | `docs/codebase-guide.md` and this file |

## Git

- Conventional Commits: `feat:`, `fix:`, `docs:`, `test:`, `refactor:`, `perf:`, `chore:`. One logical change per commit.
- Small changes may go straight to `main`. Big ones (UI redesigns, new modules) go on a branch (`feat/...`, `fix/...`) with a pull request.
- Never force-push `main`, skip hooks, or commit `node_modules/`, `target/`, `dist/` or `.env`.
- Pushing `main` deploys to the live site once CI passes. Make sure the tests pass before you push.

## Things an agent must not do

- Do not run load tests or create accounts on the live site (https://fin-books.onrender.com). Use localhost or a throwaway Docker database.
- Do not run destructive SQL against the Neon production database, and do not change Render, Neon, Sentry or GitHub settings. Those belong to the owner.
- Do not add anything that costs money (paid plans, paid APIs). The project runs entirely on free plans.
- Do not invent or enter passwords or secrets for the owner's accounts. Put secrets in env vars that the owner sets.
- Do not disable security checks, CSP rules, rate limits or tests to make something pass.

## Where to read more

- [docs/codebase-guide.md](docs/codebase-guide.md): where to find everything
- [PROJECT_GUIDELINES.md](PROJECT_GUIDELINES.md): the full coding rules
- [docs/architecture.md](docs/architecture.md): modules, request lifecycle, auth, frontend conventions
- [docs/database-design.md](docs/database-design.md): every table and constraint
- [docs/decisions/](docs/decisions/README.md): why things are the way they are
- [docs/progress.md](docs/progress.md): status, next steps, known issues
