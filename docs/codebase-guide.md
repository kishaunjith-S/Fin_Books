# Codebase guide: where to find what

A map of the Fin_Books repository for contributors. Use it to answer "where is the code for X?" and "which document explains Y?" without reading everything first.

- New to the project? Read sections 1 and 2, then follow [development.md](development.md) to get it running.
- Looking for something specific? Go to the lookup table in section 3.
- About to make a change? Section 9 has the steps for the common kinds of change.

## Contents

1. [Which document answers which question](#1-which-document-answers-which-question)
2. [The repository at a glance](#2-the-repository-at-a-glance)
3. [I want to... (lookup table)](#3-i-want-to-lookup-table)
4. [Backend map](#4-backend-map)
5. [Frontend map](#5-frontend-map)
6. [Database and migrations](#6-database-and-migrations)
7. [Tests](#7-tests)
8. [Configuration, build and operations](#8-configuration-build-and-operations)
9. [Steps for common changes](#9-steps-for-common-changes)
10. [Searching the code](#10-searching-the-code)

## 1. Which document answers which question

| Question | Read |
|---|---|
| What is Fin_Books and what can it do? | [README.md](../README.md) |
| How do I install, run and test it locally? | [development.md](development.md) |
| What are the rules I must follow when writing code? | [PROJECT_GUIDELINES.md](../PROJECT_GUIDELINES.md) |
| How do I send a pull request? | [CONTRIBUTING.md](../CONTRIBUTING.md) |
| How do the pieces fit together (modules, request flow, auth, frontend structure)? | [architecture.md](architecture.md) |
| What tables exist, and why are they shaped that way? | [database-design.md](database-design.md) |
| Why was a big choice made (Spring Boot 4, JWT, double-entry ledger, themes...)? | [decisions/](decisions/README.md), one record per decision |
| How is the live site hosted, backed up and monitored? | [deployment.md](deployment.md) |
| What is done, what is next, what are the known issues? | [progress.md](progress.md) |
| How was performance measured? | [perf/README.md](../perf/README.md) and [ADR 017](decisions/017-performance-ledger-paging-indexes-smaller-image.md) |
| I'm a coding agent (Claude Code, Codex, Copilot...) | [AGENTS.md](../AGENTS.md) |

## 2. The repository at a glance

```
Fin_Books/
├── backend/                 Spring Boot API (Java 21, Maven)
│   ├── pom.xml              dependencies; test profiles (testcontainers = default, dev-db)
│   ├── .env.example         every setting the backend reads, with fake values
│   └── src/
│       ├── main/java/com/finbooks/   one package per feature module (section 4)
│       ├── main/resources/
│       │   ├── application.properties        settings for every environment
│       │   ├── application-prod.properties   production overrides (pool size, Sentry, proxies)
│       │   ├── db/migration/                 Flyway migrations V1..V17 (section 6)
│       │   └── fonts/                        Noto Sans, used in invoice PDFs (₹ sign)
│       └── test/java/com/finbooks/   tests, same package layout as main (section 7)
├── frontend/                React app (Vite, Tailwind v4)
│   ├── package.json         scripts: dev, build, lint, test
│   ├── vite.config.js       dev proxy /api → localhost:8080, Vitest settings
│   ├── public/theme-init.js applies the saved theme before React loads (no flash)
│   └── src/                 section 5
├── docs/                    all documentation (this file included)
│   ├── decisions/           architecture decision records (ADRs)
│   ├── images/              README screenshots
│   └── setup/               SQL and PowerShell helpers for local database setup
├── perf/                    k6 load test and the seed script for 10k invoices
├── .github/
│   ├── workflows/ci.yml       tests, lint, build, Docker image on every push and PR
│   ├── workflows/codeql.yml   security scans (Java, JavaScript, Actions)
│   ├── workflows/backup.yml   nightly encrypted pg_dump of the production database
│   └── dependabot.yml         weekly grouped dependency updates
├── Dockerfile               one image: builds the frontend, then the backend, serves both
├── docker-compose.yml       that image plus a PostgreSQL, for running production locally
├── render.yaml              Render (hosting) blueprint
├── AGENTS.md                instructions for coding agents
├── PROJECT_GUIDELINES.md    coding rules
└── CONTRIBUTING.md          how to contribute
```

The backend serves the built React app in production, so there is one URL and no CORS. In development, Vite (port 5173) forwards `/api` to Spring Boot (port 8080) ([ADR 005](decisions/005-vite-proxy-instead-of-cors.md)).

## 3. I want to... (lookup table)

Paths are relative to the repository root. `be/` = `backend/src/main/java/com/finbooks/`, `fe/` = `frontend/src/`.

| I want to... | Look in |
|---|---|
| **Business rules** | |
| change how GST is calculated (CGST/SGST vs IGST, rounding) | `be/tax/GstCalculator.java`; tests in `GstCalculatorTest` |
| change invoice rules (draft → issued → paid/void, numbering) | `be/invoice/InvoiceService.java`, `InvoiceStatus.java`, `InvoiceNumberGenerator.java` |
| change how payments are split across invoices | `be/payment/PaymentService.java`, `PaymentAllocation.java` |
| change expense tax or categories | `be/expense/ExpenseService.java`, `ExpenseCategoryService.java` |
| change which ledger accounts a transaction hits | the `ledgerService.post(...)` call in the matching service (`InvoiceService`, `PaymentService`, `ExpenseService`); accounts in `be/ledger/SystemAccount.java` |
| change manual journals | `be/ledger/JournalService.java`; UI in `fe/pages/journals/` |
| change the chart of accounts or account ledger | `be/ledger/AccountService.java`, `LedgerReadService.java`, `LedgerQueries.java` |
| change a sales report (receivables aging, sales by customer or item, GST summary) | SQL in `be/reports/ReportRepository.java`, logic in `ReportService.java`, URLs in `ReportController.java`; screen definitions in `fe/pages/reports/reportDefinitions.js` |
| change a ledger report (trial balance, profit and loss, balance sheet) | `be/ledger/LedgerReadService.java`, `LedgerQueries.java`; URLs in `LedgerController.java` |
| change the dashboard | `GET /api/dashboard` in `be/reports/ReportController.java` and `ReportService.java`; `fe/pages/DashboardPage.jsx`, `fe/pages/dashboard/` |
| change the invoice PDF | `be/invoice/pdf/InvoicePdfRenderer.java` (layout), `AmountInWords.java`, `IndianRupees.java` |
| validate a GSTIN against the state | `be/common/validation/GstinMatchesStateValidator.java` |
| decide what "today" is (Indian date) | `be/common/time/IndianDates.java`; the `Clock` bean is in `be/security/SecurityConfig.java` |
| **Security and users** | |
| change who may call which URL (roles) | `be/security/SecurityConfig.java` (`authorizeHttpRequests`); roles in `be/user/Role.java` |
| change login, signup, refresh tokens | `be/security/AuthService.java`, `TokenService.java`, `AuthController.java` |
| find out which organization a request is for | `be/organization/CurrentOrganizationProvider.java` (from the token, never the request) |
| check that the user still belongs to the organization | `be/security/MembershipCheck.java` (runs on every request) |
| change team members and invitations | `be/team/TeamService.java`; UI in `fe/pages/team/TeamPage.jsx`, `fe/pages/auth/InvitePage.jsx` |
| change rate limits | `be/security/ratelimit/RateLimitFilter.java` |
| change security headers or the Content-Security-Policy | `be/security/SecurityConfig.java` (`CONTENT_SECURITY_POLICY`, `contentSecurityPolicy(...)`) |
| record something in the activity (audit) log | call `AuditLog.record(...)` inside the service's transaction; actions in `be/audit/AuditAction.java` |
| **Errors, paging, cross-cutting** | |
| change the error format | `be/common/exception/GlobalExceptionHandler.java` (RFC 9457 Problem Details) |
| throw a 404 / 409 / 400 / 401 | `ResourceNotFoundException`, `ConflictException`, `BadRequestException`, `UnauthorizedException` in `be/common/exception/` |
| change paging of list endpoints | `be/common/response/PageResponse.java`; the sort whitelist is `SORTABLE_FIELDS` in each service |
| change the request id header (`X-Request-Id`) | `be/common/web/RequestIdFilter.java` |
| change nightly cleanup (expired tokens, invitations) | `be/common/maintenance/NightlyCleanup.java` |
| serve the React app from Spring | `be/common/web/FrontendConfig.java` |
| **Frontend** | |
| add or change a page's URL | `fe/App.jsx` (route table) |
| add a link to the sidebar | `fe/components/layout/Sidebar.jsx` |
| change the top bar, quick-create menu, account menu | `fe/components/layout/TopBar.jsx` |
| change the phone menu (drawer) | `fe/components/layout/MobileNav.jsx` |
| call a new backend endpoint | add a function to the module's file in `fe/api/`; never call Axios from a page |
| change how the access token is sent or refreshed | `fe/api/client.js` |
| turn a backend error into a message | `fe/api/errors.js` |
| change login state, permissions in the UI | `fe/auth/AuthProvider.jsx`, `fe/auth/authContext.js` (`useAuth`, `usePermissions`) |
| change list filtering/paging behaviour | `fe/hooks/usePagedList.js` (filters live in the URL) |
| change create/edit form behaviour | `fe/hooks/useRecordForm.js`; the invoice editor uses `fe/hooks/useInvoiceForm.js` |
| change form validation in the browser | the page's `xxxForm.js` (e.g. `fe/pages/customers/customerForm.js`) and `fe/utils/validation.js` |
| change colours, dark mode, accents, density | `fe/index.css` (theme variables), `fe/theme/themeOptions.js`; settings page `fe/pages/settings/AppearancePage.jsx` |
| format money or dates | `fe/utils/money.js`, `fe/utils/dates.js`, `fe/utils/periods.js` |
| export CSV | `fe/utils/csv.js` (formula-safe) |
| change GST states, rates, payment modes, roles lists | `fe/constants/` |
| change error reporting (Sentry) | `fe/monitoring.js`, `fe/sentry.js`; backend `GlobalExceptionHandler.handleUnexpected` |
| **Database, build, deploy** | |
| change a table | add a new migration in `backend/src/main/resources/db/migration/` (section 6) |
| add a backend dependency | `backend/pom.xml` (explain why in the PR, and in an ADR if it is big) |
| change the Docker image | `Dockerfile` |
| change CI | `.github/workflows/ci.yml` |
| change production settings | `application-prod.properties`, `render.yaml`, and the env vars listed in [deployment.md](deployment.md) |
| restore a backup | [deployment.md](deployment.md), section 3 |

## 4. Backend map

Each package under `com.finbooks` is one module ([ADR 001](decisions/001-modular-monolith.md)). Inside a module the files follow one pattern:

| File | Role |
|---|---|
| `Xxx.java` | JPA entity (the table row). Never returned from a controller. |
| `XxxRepository.java` | Spring Data repository. Every lookup includes the organization id. |
| `XxxSpecifications.java` | search and filter conditions for list endpoints |
| `XxxRequest.java` / `XxxResponse.java` | DTOs (Java records) at the API boundary |
| `XxxService.java` | business rules and `@Transactional` boundaries |
| `XxxController.java` | HTTP only: maps URLs to service calls |

| Package | Owns | URL prefix | Notes |
|---|---|---|---|
| `organization` | the company: name, GSTIN, state, financial year | `/api/organization` | `CurrentOrganizationProvider` answers "which organization?" for every service |
| `user` | users, memberships, roles | (used by `security`, `team`) | `Role`: ADMIN, ACCOUNTANT, VIEWER |
| `security` | signup, login, refresh/logout, switching organization, JWT, CSP, rate limits | `/api/auth` | `SecurityConfig` is the single place for URL rules |
| `team` | members, role changes, invitations | `/api/team` | admins only |
| `customer`, `vendor`, `item` | contacts and the products/services catalogue | `/api/customers`, `/api/vendors`, `/api/items` | the simplest modules: copy these when you add a new one |
| `invoice` | invoices, lines, numbering, preview, issue/void, PDF | `/api/invoices` | `pdf/` draws the PDF from `InvoiceResponse` |
| `payment` | payments received and how they split across invoices | `/api/payments` | changes invoices only through `InvoiceService.receivePayment` / `reversePayment` |
| `expense` | expenses, expense tax, categories | `/api/expenses`, `/api/expense-categories` | |
| `tax` | `GstCalculator` | (no URL) | pure calculation, no database |
| `ledger` | chart of accounts, journal entries, manual journals, account ledger, trial balance, P&L, balance sheet | `/api/accounts`, `/api/journals`, `/api/reports/trial-balance`, `/profit-and-loss`, `/balance-sheet` | entries are never changed; corrections are reversing entries ([ADR 011](decisions/011-double-entry-ledger.md)) |
| `reports` | dashboard, receivables aging, sales by customer and item, GST summary | `/api/dashboard`, `/api/reports/...` | totals are summed in SQL ([ADR 010](decisions/010-reports-accrual-sql-totals.md)) |
| `audit` | the activity log | `/api/audit-events` | admins only |
| `health` | `/api/health` | `/api/health` | also `/actuator/health/liveness` and `/readiness` |
| `common` | errors, paging, validation, request id, dates, scheduling, frontend serving | | shared by all modules |

Rules between modules: a module uses another module through its **service**, never its repository. Money movements write their journal entry and audit event inside the same transaction as the record (`Propagation.MANDATORY` on `AuditLog.record`, `LedgerService` and `InvoiceService.receivePayment` / `reversePayment`).

The path a request takes (filters, token check, membership check, controller, service, repository, error handler) is drawn in [architecture.md](architecture.md), section 3.

## 5. Frontend map

```
frontend/src/
├── main.jsx            start-up: providers, router, Sentry (lazy)
├── App.jsx             the route table
├── api/                one file per backend module; client.js is the shared Axios instance
├── auth/               AuthProvider, useAuth/usePermissions, RequireAuth
├── theme/              ThemeProvider and theme choices
├── components/         shared UI: layout/, form/, list/, Menu, Skeleton, Alert, badges
├── hooks/              usePagedList, useRecordForm, useInvoiceForm, useDebouncedValue, useMediaQuery
├── pages/              one folder per screen group
├── constants/          fixed lists (GST states and rates, payment modes, roles, account types)
├── utils/              money, dates, periods, CSV, validation, file download
├── test/               test helpers: renderWithRouter, withAuth, LocationProbe, setup.js
└── index.css           Tailwind, theme variables, shared .btn/.input/.card classes
```

Screen → page → API file:

| URL | Page component(s) | API file |
|---|---|---|
| `/login`, `/signup`, `/invite/:token` | `pages/auth/` | `api/auth.js` |
| `/` | `pages/DashboardPage.jsx`, `pages/dashboard/` | `api/reports.js` |
| `/customers`, `/customers/new`, `/customers/:id` | `pages/customers/` | `api/customers.js` |
| `/vendors...` | `pages/vendors/` | `api/vendors.js` |
| `/items...` | `pages/items/` | `api/items.js` |
| `/invoices`, `/invoices/new`, `/invoices/:id` | `pages/invoices/` (`InvoicePage` opens a draft in `InvoiceEditor`, anything else in `InvoiceView`) | `api/invoices.js` |
| `/payments...` | `pages/payments/` | `api/payments.js` |
| `/expenses...`, `/expenses/categories` | `pages/expenses/` | `api/expenses.js`, `api/expenseCategories.js` |
| `/accounts`, `/accounts/:id` | `pages/accounts/` | `api/ledger.js` |
| `/journals...` | `pages/journals/` | `api/ledger.js` |
| `/reports` | `pages/reports/` | `api/reports.js` |
| `/team` | `pages/team/TeamPage.jsx` | `api/team.js` |
| `/activity` | `pages/activity/ActivityPage.jsx` | `api/audit.js` |
| `/settings/appearance` | `pages/settings/AppearancePage.jsx` | (browser only, localStorage) |

A record screen is usually three files: `XxxListPage.jsx` (uses `usePagedList`), `XxxFormPage.jsx` (uses `useRecordForm`, one page for create and edit) and `xxxForm.js` (empty values, validator, mapping to and from the API). Tests sit next to the file they test (`CustomerListPage.test.jsx`).

The frontend conventions (money sent as text, filters in the URL, theme colours only, the invoice preview) are listed in [architecture.md](architecture.md), section 8.

## 6. Database and migrations

Flyway owns the schema ([ADR 002](decisions/002-flyway-owns-schema.md)); Hibernate only checks it (`ddl-auto=validate`). Files are in `backend/src/main/resources/db/migration/`:

| Migration | Adds |
|---|---|
| V1, V2 | `organizations`, the seeded Demo Company |
| V3, V4, V5 | `customers`, `vendors`, `items` |
| V6, V7 | `invoices`, `invoice_items`, `invoice_number_sequences` |
| V8, V9 | GST rules, seller name on invoices |
| V10 | `payments`, `payment_allocations` |
| V11 | `expense_categories`, `expenses` |
| V12, V13 | `users`, `organization_members`, `refresh_tokens`, `organization_invitations` |
| V14, V15 | `accounts`, `journal_entries`, `journal_lines`, manual journals |
| V16 | `audit_events` |
| V17 | ledger index by organization (performance) |

The next migration is `V18__<what_it_does>.sql`. Never edit one that has been applied: the live database has already run it. Each table's columns and constraints are explained in [database-design.md](database-design.md).

## 7. Tests

| What | Where | How to run |
|---|---|---|
| Backend, all | `backend/src/test/java/com/finbooks/` | `cd backend && ./mvnw test` (Windows: `.\mvnw.cmd test`). Needs Docker: Testcontainers starts a throwaway PostgreSQL 18. |
| Backend, one class | | `./mvnw test -Dtest=CustomerServiceTest` |
| Backend, without Docker | | `./mvnw test -P dev-db` (uses your local database from `backend/.env`) |
| Frontend, all | `*.test.jsx` / `*.test.js` next to the code | `cd frontend && npm test` |
| Frontend, one folder | | `npx vitest run src/pages/customers` |
| Frontend lint and build | | `npm run lint && npm run build` |
| Load test | `perf/` | see [perf/README.md](../perf/README.md); never run it against the live site |

Kinds of backend test, by name:

- `XxxServiceTest`: unit tests with Mockito, no database. A fixed `Clock` and a lambda `CurrentOrganizationProvider` (`() -> 1L`) make them repeatable.
- `XxxRepositoryTest`: queries against the real PostgreSQL.
- `XxxControllerTest`: HTTP status codes, validation and error bodies.
- `*FlowTest`, `*ConcurrencyTest` (in `security/`, `ledger/`, `invoice/`, `payment/`): whole journeys through the running app, such as signup → invite → role change, or two payments racing for one invoice. `security/TestAccounts.java` creates the users and organizations they need.

Frontend tests mock the `api/` module (never real HTTP) and find elements by role and label, like a user would. `test/withAuth.jsx` wraps a component as a logged-in user with a given role; `test/renderWithRouter.jsx` renders a page at a URL.

The current test counts are in [progress.md](progress.md), "Testing status".

## 8. Configuration, build and operations

| Topic | Where |
|---|---|
| Settings the backend reads | `backend/.env.example` (local), `application.properties`, `application-prod.properties` |
| Secrets | `backend/.env` locally (ignored by Git), Render env vars in production. Never committed. |
| Local database setup | `docs/setup/create-database.sql`, `set-db-password.ps1`, `join-demo-company.sql` |
| Production image | `Dockerfile` (frontend build → backend build → small runtime), [ADR 013](decisions/013-one-image-production-profile.md) |
| Run production locally | `docker compose --env-file backend/.env up --build` |
| Hosting | `render.yaml`, [deployment.md](deployment.md), [ADR 015](decisions/015-free-deployment-render-neon.md) |
| Backups, error alerts, uptime, security scans | `.github/workflows/backup.yml`, `codeql.yml`, `dependabot.yml`, [ADR 018](decisions/018-backups-error-alerts-uptime-security-scans.md) |
| Logs and request ids | every response has `X-Request-Id`; the same id is in the server log line |

## 9. Steps for common changes

**Add a field to an existing record** (example: a "website" on customers):

1. New migration `V18__customer_website.sql` with `ALTER TABLE customers ADD COLUMN ...`.
2. Add the field to the entity `Customer.java`, then to `CustomerRequest` (with Bean Validation) and `CustomerResponse`.
3. Copy it in `CustomerService` (create and update).
4. Tests: `CustomerServiceTest`, and `CustomerControllerTest` if it is validated.
5. Frontend: `pages/customers/customerForm.js` (empty value, validation, mapping), an input in `CustomerFormPage.jsx`, and a column in `CustomerListPage.jsx` if it should be listed. Update their tests.
6. Update the table in [database-design.md](database-design.md).

**Add a new module** (example: credit notes): follow the order in [PROJECT_GUIDELINES.md](../PROJECT_GUIDELINES.md), section 1. Design the table in `database-design.md`, write the migration, then entity → repository (with organization id in every method) → service → controller → tests. Use `customer/` as the template. If money moves, post a journal entry through `LedgerService` and record an `AuditLog` event in the same transaction. Then add `api/<module>.js`, the pages, the routes in `App.jsx` and a sidebar link. Add a decision record if you chose something new.

**Change a URL's permissions**: edit the matcher list in `SecurityConfig.apiSecurity` (order matters: the first match wins) and add a case to `security/RoleRulesTest`.

**Change the look**: use the theme classes (`bg-surface`, `text-slate-*`, `brand-*`, `btn`, `input`, `card`) and check light mode, dark mode and a 375 px wide phone screen ([ADR 016](decisions/016-themes-and-design-system.md)).

## 10. Searching the code

| To find | Search for |
|---|---|
| the endpoint behind a URL | `@GetMapping`, `@PostMapping`... with the path, or `@RequestMapping("/api/xxx")` |
| who calls an endpoint from the UI | the path (`'/invoices'`) in `frontend/src/api/` |
| where a page is used | its name in `frontend/src/App.jsx` |
| every place money is posted to the ledger | `ledgerService.post` / `ledgerService.reverse` / `ledgerService.repost` |
| every audit event | `auditLog.record` |
| the sort fields a list accepts | `SORTABLE_FIELDS` |
| why something was built a certain way | the class's Javadoc first, then `docs/decisions/` |

Most classes start with a comment explaining why they exist; read it before changing the class.
