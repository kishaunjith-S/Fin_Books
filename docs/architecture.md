# Fin_Books Architecture

Last updated: 2026-12-16 (end of Phase 1)

## 1. Overview

Fin_Books is three programs that talk over the network:

```
┌─────────────────┐   HTTP + JSON    ┌──────────────────────────┐   SQL (JDBC)   ┌────────────┐
│  React app      │ ───────────────▶ │  Spring Boot backend     │ ─────────────▶ │ PostgreSQL │
│  (in browser)   │ ◀─────────────── │  (one Java process)      │ ◀───────────── │ fin_books  │
└─────────────────┘                  └──────────────────────────┘                └────────────┘
   screens, input,                      business rules, security,                 stores data,
   display formatting                   money maths, validation                   enforces constraints
```

| Part | Technology | Dev address |
|---|---|---|
| Frontend | React 19, Vite, React Router, Tailwind CSS, Axios | http://localhost:5173 |
| Backend | Java 21, Spring Boot 4.2, Maven | http://localhost:8080 |
| Database | PostgreSQL 18, Flyway, Hibernate (JPA) | localhost:5432, database `fin_books` |

## 2. Backend: modular monolith

One deployable application, split into feature modules with clear boundaries ([ADR 001](decisions/001-modular-monolith.md)).

```
backend/src/main/java/com/finbooks/
├── FinBooksApplication.java   entry point (@SpringBootApplication scans com.finbooks.*)
├── health/                    GET /api/health                    ✅ built
├── config/                    framework configuration            planned
├── common/
│   ├── exception/             GlobalExceptionHandler + shared exceptions   ✅ built
│   ├── payment/               PaymentMode (payments received and expenses) ✅ built
│   ├── response/              PageResponse (JSON shape of every paged list) ✅ built
│   ├── crypto/                SecureTokens (random tokens and their hashes) ✅ built
│   ├── time/                  IndianDates (today in India, financial year) ✅ built
│   ├── maintenance/           NightlyCleanup (expired refresh tokens and invitations) ✅ built
│   └── web/                   FrontendConfig (serves the React build, page fallback), RequestIdFilter ✅ built
├── security/                  Spring Security config, JWT, /api/auth (sign-up, login, refresh, logout, me), ratelimit/ (per-address limits on /api/auth) ✅ built
├── audit/                     audit log: AuditLog.record (in the caller's transaction), GET /api/audit-events (admins) ✅ built
├── organization/              tenants: GET/PUT /api/organization  ✅ built
├── user/                      users, organization memberships, roles ✅ built
├── team/                      /api/team: members, roles, invitation links ✅ API + screens
├── customer/                  CRUD, search, filters, paging         ✅ built
├── vendor/                    CRUD, search, paging                  ✅ built
├── item/                      goods/services, HSN/SAC, price, GST rate ✅ built
├── invoice/                   drafts, GST rules, issue/void, PDF  ✅ API + screens + PDF (invoice/pdf: OpenPDF renderer)
├── payment/                   payments received, split across invoices ✅ API + screens
├── expense/                   expenses and their categories (GST via tax/)  ✅ API + screens
├── tax/                       GstCalculator, shared by invoices and expenses ✅ built
├── ledger/                    chart of accounts, journal entries, posting rules, manual journals, trial balance, P&L, balance sheet ✅ built
└── reports/                   /api/dashboard, /api/reports/*: SQL totals, read-only ✅ API + screens
```

Every class must live under `com.finbooks`, or component scanning will not find it.

### Layers inside a module

```
Controller   HTTP in/out, input validation, status codes
Service      business rules, transactions (@Transactional)
Repository   database access (Spring Data JPA interface)
Entity       Java class mapped to a table (never returned by the API)
DTO          request/response shapes (records), the API contract
```

### Rules between modules

- A module uses another module only through its **service**, never its repository. Example: `InvoiceService` calls `CustomerService`, not `CustomerRepository`, so customer rules (including organization checks) live in one place.
- Entities never leave the backend. Controllers return DTOs.

## 3. Request lifecycle

```
React → axios GET /api/... (Authorization: Bearer ...) → Vite dev proxy (:5173) → Tomcat (:8080)
      → Spring Security filter chain (checks the token) → DispatcherServlet → Controller → Service → Repository → Hibernate → JDBC → PostgreSQL
      ← entity → DTO → Jackson JSON ← HTTP status + body
```

If anything throws, `GlobalExceptionHandler` turns it into a Problem Details JSON body with the right status code ([ADR 007](decisions/007-problem-details-error-format.md)).

In development the browser only talks to Vite. Vite forwards every `/api/*` request to Spring Boot, so there are no cross-origin (CORS) calls ([ADR 005](decisions/005-vite-proxy-instead-of-cors.md)).

## 4. Responsibilities

| Concern | Frontend | Backend |
|---|---|---|
| Validation | instant feedback | enforces every rule again |
| Money, GST, totals | shows the backend's preview (`POST /api/invoices/preview`); never calculates tax itself | calculates with `BigDecimal`; ignores client totals |
| Invoice numbers, status changes | display | generates and enforces |
| Organization | never decides | taken from the logged-in user's token |
| Permissions | hides menus | rejects with 403 |
| Formatting (₹, dates) | yes | sends plain values |

The browser is untrusted: anything the frontend checks, the backend checks again.

## 5. Multi-tenancy (organizations)

Every business table gets an `organization_id` from Phase 3 onwards ([ADR 003](decisions/003-organization-id-from-phase-3.md)). Services ask `organization/CurrentOrganizationProvider` which organization the request is for. It is an interface; `security/TokenIdentity` answers with the `org` claim (and, as `user/CurrentUserProvider`, the `sub` claim) of the logged-in user's access token, which Spring Security has already checked (signature, expiry) before the request reaches a controller. The organization is never taken from the request body or URL. Unit tests pass a lambda: `() -> ORG_ID`.

## 5a. Authentication

See [ADR 008](decisions/008-jwt-access-and-refresh-tokens.md). A login returns a 15-minute JWT access token in the body and a 14-day refresh token in an httpOnly cookie limited to `/api/auth`. Spring Security's `BearerTokenAuthenticationFilter` checks the token on every `/api/**` request; only `/api/health` and `/api/auth/signup|login|refresh|logout` are public. Missing or bad tokens get a 401 Problem Details body from `SecurityConfig`.

**Roles** ([ADR 009](decisions/009-roles-checked-on-every-request.md)): after the token is checked, `security/MembershipCheck` reads the caller's current role in the token's organization from the database (a removed member gets 401 at once). `SecurityConfig` holds the one rule table: reading is open to every member, changes need ADMIN or ACCOUNTANT, `/api/team/**` changes, invitations and `/api/organization` need ADMIN. Rules that depend on data (at least one admin, not your own role) live in `team/TeamService`. Invitation links are public at `/api/auth/invitations/{token}`.

## 6. Configuration and secrets

- `backend/src/main/resources/application.properties` holds settings, with placeholders like `${DB_PASSWORD}`.
- Real values live in `backend/.env` (git-ignored), imported through `spring.config.import=optional:file:.env[.properties]`. The app must be started from `backend/` for this relative path to resolve.
- `backend/.env.example` lists every key with fake values and is committed.
- `JWT_SECRET` (signs access tokens) is a secret like the DB password: each developer generates their own; the app refuses to start without one.
- The app connects as `finbooks_app`, a non-superuser role that owns only the `fin_books` database.

## 7. Database schema management

Flyway owns the schema: every change is a versioned SQL file in `backend/src/main/resources/db/migration/`. Hibernate runs with `ddl-auto=validate` and only checks that entities match the tables ([ADR 002](decisions/002-flyway-owns-schema.md)). See [database-design.md](database-design.md).

## 8. Frontend structure

```
frontend/src/
├── main.jsx                  mounts <App/> inside <ThemeProvider>, <BrowserRouter> and <AuthProvider>
├── App.jsx                   route table: URL → page (/login, /signup public; the rest inside <RequireAuth>)
├── auth/                     AuthProvider (login state, refresh on page load, accept invitation, switch organization), authContext.js (useAuth, usePermissions), RequireAuth (route guard)
├── index.css                 Tailwind import, theme variables (light/dark, accents, density, sidebar, chart colours) and the shared .btn/.input/.card/.link/.skeleton classes (ADR 016)
├── theme/                    themeOptions.js (choices, defaults, read/apply), ThemeProvider (saves to localStorage, follows the device's dark mode), themeContext.js (useTheme)
├── api/
│   ├── client.js             shared Axios instance (baseURL /api); access token in memory, Bearer header, on 401 one shared refresh then retry
│   ├── auth.js               signup, login, refresh, logout, invitations, my organizations, switch
│   ├── team.js               members, roles, invitations
│   ├── audit.js              the activity list (admins)
│   ├── reports.js            dashboard and the reports
│   ├── ledger.js             chart of accounts, account ledger, manual journals
│   ├── errors.js             Problem Details → message for the user
│   ├── customers.js          one file of API functions per backend module
│   ├── vendors.js
│   ├── items.js
│   ├── invoices.js          includes previewInvoice (totals without saving), issue/void, downloadInvoicePdf (Blob), unpaid filter
│   ├── payments.js          list, record, delete, payments of one invoice
│   ├── expenses.js          CRUD + previewExpenseTax
│   └── expenseCategories.js list, add, rename, activate/deactivate, delete
├── components/
│   ├── layout/               AppLayout (frame + <Outlet/>), Sidebar (grouped, collapsible), TopBar (quick create, theme switch, account menu), Logo, OrganizationSwitcher
│   ├── form/                 FormField, StateSelect, RecordFormLayout (+ FormSection)
│   ├── list/                 ListPageHeader, Pagination, shared table/filter classes
│   ├── Menu.jsx              dropdown menu (outside click and Escape close it)
│   ├── Skeleton.jsx          loading placeholders (Table, Page, Record)
│   ├── Alert.jsx
│   ├── StatusBadge.jsx
│   └── InvoiceStatusBadge.jsx  Draft/Issued/Paid/Void, or Overdue (worked out, not stored)
├── constants/                fixed reference data (GST state codes, offered GST rates, payment modes)
├── hooks/                    usePagedList (URL filters + fetch + paging), useRecordForm (load/validate/save/delete), useInvoiceForm (lines, live preview, save/issue/delete), useDebouncedValue
├── utils/                    validation.js (shared contact checks, API → form values), money.js (₹ formatting), dates.js (ISO dates, never shifted by time zone), saveFile.js (Blob → downloaded file), periods.js (financial year, period picker choices), csv.js (CSV text, formula-safe)
└── pages/                    one component per screen; folders per module (customers/, ..., activity/: the audit log, admins only)
```

Conventions:
- Pages never call Axios directly; they call functions in `api/`.
- List filters and the current page live in the URL query string (`useSearchParams`), so a view survives a refresh and can be shared.
- Styling is Tailwind utility classes plus the shared component classes in `index.css` (`btn btn-primary`, `input`, `card`, `link`). Colours come from theme variables, never hex values in components, so light/dark mode and the accent apply everywhere ([ADR 016](decisions/016-themes-and-design-system.md)).
- `public/theme-init.js` applies the saved theme before React starts, so pages do not flash; it is a file, not an inline script, because of the CSP.
- Forms validate in the browser for quick feedback, then show the backend's `fieldErrors` (400) next to the matching inputs and other Problem Details (409, 404) above the form. The backend stays the real check.
- Create and edit share one form page (`/customers/new`, `/customers/:id`).
- A new record screen = an API file, a `xxxForm.js` (empty values, validator, API map, optional `toRequest`) and two thin pages using `usePagedList` / `useRecordForm` (pass `nameOf` if the record has no `displayName`).
- Money is sent to the backend as text (`"12.50"`), never as a JavaScript number, so it reaches `BigDecimal` exactly.
- Tax is calculated in one place, the backend. The invoice editor sends the draft to `POST /api/invoices/preview` 0.4 s after typing stops (an older request is cancelled), so the totals on screen are exactly what saving will store.
- `/invoices/:id` opens a draft in the editor and anything else in the read-only view: an issued invoice never changes. `print:` classes hide the app frame when printing.
- The record-payment form adds and compares money in whole paise (integers), never as JavaScript decimals, and still sends text. The server decides: it re-checks every share against the locked invoice.
- The payment module changes invoices only through `InvoiceService.receivePayment` / `reversePayment`, which must run inside the caller's transaction (`Propagation.MANDATORY`), so a payment and its invoices are saved or rolled back together.
- Reports (`pages/reports/reportDefinitions.js`) describe each report once as a table of columns, rows and totals; `ReportTable` draws it and Export CSV writes the same rows, so screen and file match. Sales are counted when invoiced and before GST ([ADR 010](decisions/010-reports-accrual-sql-totals.md)).
- Money moves are also written to the ledger ([ADR 011](decisions/011-double-entry-ledger.md)): `InvoiceService`, `PaymentService` and `ExpenseService` call `LedgerService.post` / `reverse` / `repost` inside their own transactions, so a record and its journal entry are saved together. Entries never change; corrections are reversing entries. People write manual journals through `JournalService` ([ADR 012](decisions/012-manual-journals-and-ledger-reports.md)); the profit and loss and the balance sheet are read from the ledger.
- The official copy of an invoice is the PDF from `GET /api/invoices/{id}/pdf`, drawn by the backend (`InvoicePdfRenderer`, OpenPDF) from the same `InvoiceResponse` the API returns, so no figure is calculated twice.

## 9. Local development

| Task | Folder | Command |
|---|---|---|
| Run backend | `backend/` | `.\mvnw.cmd spring-boot:run` |
| Backend tests | `backend/` | `.\mvnw.cmd test` |
| Run frontend | `frontend/` | `npm run dev` |
| Frontend build | `frontend/` | `npm run build` |
| Git | anywhere in the repo | `git ...` |

PostgreSQL runs as a Windows service ([ADR 004](decisions/004-postgres-native-install.md)).

## Production (Phase 10)

One Docker image ([Dockerfile](../Dockerfile), [ADR 013](decisions/013-one-image-production-profile.md)) runs the jar with the React build inside `static/`; Spring Boot serves both the pages and `/api` on one port, so the browser talks to one address, as it does through Vite's proxy in development. The `prod` profile adds forwarded-header support, graceful shutdown, a small connection pool and JSON logs; the host checks `/actuator/health/liveness` and `/readiness`. Secrets come only from the host's environment variables.

The public demo runs on Render's free plan with a Neon PostgreSQL database ([render.yaml](../render.yaml), [docs/deployment.md](deployment.md), [ADR 015](decisions/015-free-deployment-render-neon.md)). Render deploys a commit after GitHub Actions passed. The image's class archive (CDS) and the small-machine JVM settings keep the start on 0.1 CPU near 70 seconds.

Requests pass through RequestIdFilter, then RateLimitFilter (only `/api/auth/*`, per client address), then Spring Security, which adds the browser security headers (CSP, HSTS behind HTTPS, referrer and permissions policies) to every response ([ADR 014](decisions/014-rate-limits-headers-audit-log.md)).
