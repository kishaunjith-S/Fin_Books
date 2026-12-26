# Fin_Books Progress Tracker

Last updated: 2026-12-26

## Current position

| | |
|---|---|
| Phase | **3: Organizations, customers, vendors, complete** |
| Done in Phase 3 | Organization profile; Customer and Vendor modules (CRUD, search, filters, pagination, activate/deactivate, delete) |
| Phase 4 | **Frontend foundation, complete** |
| Done in Phase 4 | React Router, Tailwind CSS, app layout (sidebar + top bar), customer list screen (search, type/status filters, paging, filters in the URL), customer create/edit form (client + server validation, activate/deactivate, delete), vendor list and form screens on shared hooks, frontend tests (Vitest + React Testing Library) |
| Phase 5 | **Invoicing, complete** |
| Done in Phase 5 | Items (table, API, screens); invoice tables (V6) and draft invoices API with server-side GST; invoice numbering (V7): issue and void; GST rules (V8); invoice screens (list, draft editor with live totals, issued view with void and print); invoice PDF download (V9 seller name) |
| Phase 6 | **Payments and expenses, complete** |
| Done in Phase 6 | Payments received (V10): one payment split across a customer's invoices, invoice status and balance kept in step, delete to undo; expenses (V11) with categories and GST worked out by the backend |
| Phase 7 | **Authentication and security, complete** |
| Done in Phase 7 | 7a: users, organization memberships and refresh tokens (V12); sign-up creates an organization and its admin; login with lockout; JWT access tokens and rotating refresh tokens; every API call needs a token and works only on the token's organization; login and sign-up screens. 7b: invitation links (V13), roles checked on every request, team page, organization switcher, buttons hidden for viewers |
| Phase 8 | **Dashboard and reports, complete** |
| Done in Phase 8 | Dashboard (receivables, overdue, this month's sales, money received and expenses, profit for the financial year, 12-month chart, most overdue invoices, recent payments); reports page with profit and loss, receivables aging, sales by customer, sales by item and GST summary, each with a period picker and CSV export |
| Phase 9 | **Double-entry ledger, done** |
| Done in Phase 9 | 9a: chart of accounts and journal entries (V14) with database guards, automatic posting from invoices, payments and expenses, reversals, existing records posted by the migration, chart of accounts and account ledger screens, trial balance. 9b: manual journals and their reversal, accounts people add (edit, deactivate), profit and loss and balance sheet from the ledger |
| Phase 10 | **Production readiness, complete** |
| Done in Phase 10 | 10a: one Docker image (React app + API), `prod` profile, Actuator health checks, JSON logs with request ids, docker compose, tests on Testcontainers, CI builds the image. 10b: per-address rate limits on login, sign-up, refresh and invitations (429), CSP/HSTS/referrer/permissions headers, an append-only audit log with an admin Activity page, nightly clean-up of expired tokens and invitations. 10c: free public deployment at https://fin-books.onrender.com (Render + Neon), deploys only after CI passes, starts in about 70 s on 0.1 CPU, rate limit checked live behind Cloudflare. 10d: measured at 10k invoices, paged account ledger, ledger queries scoped to the organization (V17), lazy-loaded pages, a 547 MB Alpine image, k6 load test |
| UI redesign | **Done (PR #3)** ([ADR 016](decisions/016-themes-and-design-system.md)): light/dark/system themes, 6 accent colours, compact density, light or dark sidebar, collapsible grouped sidebar, quick-create menu, account menu, Appearance page, skeleton loading, dashboard cards with icons, split-screen login |
| Mobile layout | **Done (branch `feat/mobile-ui`)**: under 768 px the menu is a slide-in drawer opened from the top bar, lists hide secondary columns (the invoice list becomes two-line rows), invoice lines become cards, wide forms and tables no longer stretch the page |
| Production quick wins | **Done** ([ADR 018](decisions/018-backups-error-alerts-uptime-security-scans.md)): nightly encrypted database backup (GitHub Actions, 30 days), Sentry error alerts (off until `SENTRY_DSN` is set), connection pool that empties when idle so an uptime monitor cannot use up Neon's free hours, Dependabot and CodeQL |
| Contributor docs | **Done**: [codebase guide](codebase-guide.md) (where to find what, module and screen maps, steps for common changes) and [AGENTS.md](../AGENTS.md) for coding agents |
| Exact next step | Email sending (password reset, verification, invitations), then emailed invoices and stored PDFs |

## Roadmap

| Phase | Topic | Status |
|---|---|---|
| 1 | Foundation | ✅ Complete |
| 2 | Spring Boot fundamentals (DI, layers, DTOs, exceptions, validation) | ✅ Complete (practised through the Organization and Customer modules) |
| 3 | Organizations, customers, vendors | ✅ Complete |
| 4 | Frontend foundation (routing, layout, Tailwind, customer/vendor screens) | ✅ Complete |
| 5 | Invoicing (items, GST, numbering, PDF) | ✅ Complete |
| 6 | Payments and expenses | ✅ Complete |
| 7 | Authentication and security (JWT, roles, organization isolation) | ✅ Complete |
| 8 | Dashboard and reports | ✅ Complete |
| 9 | Advanced accounting (double entry, ledger, trial balance) | ✅ Done |
| 10 | Production readiness (Docker, deployment, performance) | ✅ Complete (live at https://fin-books.onrender.com) |

## Phase 1: completed tasks

| Task | Verified by | Commit |
|---|---|---|
| Architecture, communication and responsibilities explained | discussion | — |
| Java 21 installed, `JAVA_HOME` updated | app reports "using Java 21" | — |
| Spring Boot 4.2 backend generated (`com.finbooks`) | app starts on 8080 | `244a4e4` |
| `GET /api/health` | 200 + `{"status":"UP",...}`; POST → 405 | `244a4e4` |
| Git repository + GitHub remote | push to `origin/main` | `244a4e4` |
| PostgreSQL 18 + `finbooks_app` role + `fin_books` database | HikariCP connects; Flyway creates history table | `dc50e30` |
| JPA + Flyway configured, secrets in `.env` | `mvnw test` passes (1/1) | `dc50e30` |
| React app (Vite) calling the backend through the dev proxy | browser shows "UP · fin-books"; build + lint pass | `5e36fe0` |
| Project documentation | this file and the docs folder | (docs commit) |

## Phase 2: completed tasks

| Task | Verified by | Commit |
|---|---|---|
| `GlobalExceptionHandler` + `ResourceNotFoundException` (404) + `ConflictException` (409), Problem Details format, stack traces off | 7 `@WebMvcTest` tests; live app returns Problem Details for 404 and 405 | `526c901` |
| `organizations` table (V1) + default organization (V2) | Flyway applied v1 and v2; Hibernate `validate` passes | (this commit) |
| Organization entity, repository, service, controller, DTOs; `CurrentOrganizationProvider`; `GET`/`PUT /api/organization` | 5 Mockito service tests + 3 controller tests; live GET 200, PUT 200 (trimmed name, upper-cased GSTIN), invalid PUT 400 with fieldErrors | `1c7842f` |

## Phase 3: completed tasks

| Task | Verified by | Commit |
|---|---|---|
| `customers` table (V3): FK to organizations with RESTRICT, per-organization unique name (case-insensitive index) and GSTIN, format checks | Flyway applied v3; Hibernate `validate` passes; repository test proves the database rejects a duplicate name | (customer commit) |
| Customer entity (`@ManyToOne` LAZY organization, enum, `@PrePersist`/`@PreUpdate`), repository, search specifications | 9 `@DataJpaTest` tests against PostgreSQL (isolation, search, filters, paging, constraints) | (customer commit) |
| `CustomerService` + `CustomerController`: list/get/create/update/activate/deactivate/delete; `PageResponse`; `BadRequestException` (400) and database-constraint → 409 mapping | 9 Mockito service tests + 7 controller tests; live: 201 + Location, 409 duplicate, search, paging, 400 bad sort, 404, deactivate/activate, 204 delete | `4ec736a` |
| `vendors` table (V4) and Vendor module (entity, repository, specifications, DTOs, service, controller) | 9 service + 6 controller + 8 repository tests; live: 201 + Location, 409 duplicate name (case-insensitive), search by contact person, 400 validation and bad sort, deactivate + filter, 204 delete then 404 | `ad7fb42` |
| React Router + Tailwind, app layout, customer list screen | browser: list loads, search updates `?search=`, filters restored from the URL, empty state, 404 page, no console errors; lint + build pass | `2a4e6a0` |
| Customer create/edit form: shared `FormField`, GST state list, client validation, backend `fieldErrors` shown per field, 409 shown above the form, GSTIN auto-fills the state, activate/deactivate, delete with confirm, "Saved" message on the list | browser: empty submit shows field errors, GSTIN fills state and clears its error, duplicate name shows 409 message, create/edit/deactivate/delete round trip, unknown id shows the 404 message; lint + build pass | `050d48c` |
| Vendor list and form screens; shared `usePagedList` and `useRecordForm` hooks, `RecordFormLayout`, `Pagination`, `ListPageHeader`, `Alert`, `StateSelect`, `validateContact`; customer pages moved onto them | browser: vendor search by contact person, field errors, GSTIN fills state, 409 duplicate, create/edit/deactivate/delete, inactive filter, not-found message; customer list filter and edit form (incl. 409) re-checked; lint + build pass | `a5f3f0b` |
| Frontend tests: Vitest (jsdom) + React Testing Library; validation, Pagination, vendor list (load, paging, debounced search, URL filters, error) and vendor form (client errors, GSTIN → state, create, backend 400 fieldErrors, 409, load, deactivate, confirmed delete, 404) | 23/23 pass; the fieldErrors test was checked to fail when that handling is removed | `d0933fa` |

## Phase 5: completed tasks

| Task | Verified by | Commit |
|---|---|---|
| `items` table (V5): GOODS/SERVICE, HSN/SAC (SAC ⇔ service check), `NUMERIC` price and GST rate, unique name and SKU per organization ignoring case | Flyway applied v5; Hibernate `validate` passes; 12 repository tests prove each constraint | (this commit) |
| Item module: entity, repository, specifications, DTOs (`BigDecimal` money), service (code ↔ type rule, 409 duplicates), controller `/api/items` | 12 service + 6 controller tests; live: price `"0.10"` stored exactly, service with HSN code → 400 | (this commit) |
| Item list and form screens; `useRecordForm` gains `toRequest` and `nameOf` options; ₹ formatting with Indian grouping | 16 new Vitest tests (the SAC rule was checked to make 2 of them fail when removed); browser: create service, list, 409 duplicate name on edit; customer edit title re-checked; lint + build pass | `6a27dad` |
| `invoices` + `invoice_items` tables (V6): statuses, number only when issued, copied customer/item details, stored totals with add-up and CGST/SGST-or-IGST checks, deferred unique line numbers, foreign-key indexes | Flyway applied v6; Hibernate `validate` passes; 7 repository tests (lines saved in order, lines replaced, cascade delete, invoiced customer and item cannot be deleted, bad totals and numbered draft rejected) | (this commit) |
| `GstCalculator` (per-line CGST + SGST or IGST, HALF_UP to the paisa) and draft invoice API `/api/invoices` (list, get, create, update, delete; lines default from the item; inactive customer/item and due date before invoice date rejected) | 7 calculator tests written first; 11 service + 6 controller tests; live: draft with item, overridden and one-off lines, CGST + SGST, edit to another state → IGST, deleting the invoiced customer → 409 | `639ac79` |
| Invoice numbering (V7): `invoice_number_sequences` counter locked with `SELECT … FOR UPDATE`, invoice row locked for every change, `POST /api/invoices/{id}/issue` and `/void`, `issued_at` / `voided_at` with checks | 7 new service + 2 controller + 3 repository tests; `InvoiceIssueConcurrencyTest` (8 drafts issued at once get INV-000001…8; one draft issued twice at once is issued once); removing either lock was checked to make it fail; live: issue → INV-000001, re-issue/edit/delete → 409, void a draft → 409, issue + void → VOID keeps INV-000002 | `9d54193` |
| GST rules (V8): seller GSTIN/state copied onto invoices, no GST without a GSTIN (line rate 0, database check), stale draft cannot be issued (409); `@GstinMatchesState` custom constraint + database checks for organizations, customers, vendors; frontend check in `validateContact`. Demo Company given sample GSTIN `29AAAAA0000A1Z5` | 4 validator + 2 service + 1 controller + 2 repository tests and 1 frontend test; removing the 0% rule was checked to fail its test; live: customer and organization with another state's GSTIN → 400 on `gstin`, unregistered draft → no tax, stale draft issue → 409 | `8c222fb` |
| Invoice screens: `POST /api/invoices/preview` (works out a draft like saving, saves nothing); invoice list (Draft #id until issued, Overdue badge worked out in the browser); draft editor (`useInvoiceForm`: item and customer pickers fill the line, place of supply and due date; live totals from the preview, debounced and cancelled when out of date; line errors by position); issued view laid out as a tax invoice (CGST/SGST or IGST columns, Void with confirmation, Print without the app frame) | 1 service + 2 controller tests (removing the "never saves" rule was checked to fail); 7 form-logic + 6 page + 1 list frontend tests (sending previews while the form is invalid was checked to fail); browser: new invoice with an item and a one-off line, Karnataka → CGST + SGST, Maharashtra → IGST ₹45,045.00 on ₹2,50,250.00, saved as draft, reopened, issued as INV-000003, voided | `1f99664` |
| Invoice PDF: OpenPDF 3.0.8 + embedded Noto Sans (for ₹); `GET /api/invoices/{id}/pdf` (attachment named after the number; drafts → 409); `AmountInWords` (Indian lakh/crore), `IndianRupees` (2,95,295.00 grouping), VOID stamp dated in India's time zone, only the tax columns in use; V9 copies the seller name onto invoices (refreshed on issue); Download PDF button (`saveFile`; error bodies read back from the Blob) | `AmountInWordsTest` 16 written first (all failed on a stub), `IndianRupeesTest` 9, `InvoicePdfRendererTest` 6 (reads the PDF text back; the ₹ tests were checked to fail without the embedded font), 3 service + 2 controller tests, 1 frontend test; live: INV-000001 and INV-000003 downloaded (200, application/pdf, ~35 KB) and inspected as images, V9 filled the names on existing invoices, browser download saved as INV-000001.pdf, a 404 shows its message | (this commit) |

## Phase 6: completed tasks

| Task | Verified by | Commit |
|---|---|---|
| Payments received (V10): `payments` + `payment_allocations` tables, `invoices.amount_paid` with checks tying it to the status; `payment` module (`/api/payments`: list, get, record, delete, `for-invoice/{id}`; no editing); `InvoiceService.receivePayment` / `reversePayment` (`MANDATORY` transaction, invoices locked in id order, same customer only, no overpaying, ISSUED ⇄ PARTIALLY_PAID ⇄ PAID); an invoice with payments cannot be voided; invoice list `unpaid` filter; balance due in the invoice API and PDF. Screens: payments list, record form (customer → unpaid invoices oldest first, "Apply oldest first", amount left to apply, worked out in paise), payment view with Delete; invoice view gains Record payment, Payments received and the balance; invoice list gains Balance due | 6 invoice service + 7 payment service + 6 controller + 8 repository tests; `PaymentConcurrencyTest` (8 payments of 300 at once on an invoice of 1000 → 3 recorded, 5 refused, amount paid = sum of shares; payments listing the same two invoices in opposite orders do not deadlock), checked to fail without the lock (8 recorded); 1 renderer test; 5 form-logic + 4 form + 1 view + 1 invoice page frontend tests (oldest-first without the balance cap was checked to fail 3 of them); browser: ₹1,20,000 split across INV-000004 and INV-000001, statuses Paid / Partially paid with ₹10,095 due, PDF shows the balance, overpay / duplicate share / void a paid invoice refused (409 / 400 / 409), deleting put both back to Issued | `be63349` |
| Expenses (V11): `expense_categories` (9 defaults per organization, unique name ignoring case) and `expenses` (category, optional vendor, amount before tax, CGST + SGST or IGST, total, mode, checks that the total adds up and that there is no GST without a vendor). `GstCalculator` moved to a shared `tax` package and `PaymentMode` to `common.payment`. API `/api/expenses` (list with search, category, vendor and date filters; get, create, update, delete; `POST /preview` for the tax) and `/api/expense-categories` (list, add, rename, activate/deactivate, delete only if unused → 409). Only a vendor with a GSTIN charges GST (rate stored as 0 otherwise); an inactive category or vendor can stay on an expense but not be newly chosen. Screens: expense list (filters in the URL, GST column), expense form (rate turned off without a GSTIN vendor, live tax from the preview), categories page; `RecordFormLayout` gains `hasStatus` | 12 service + 5 category service + 6 controller + 8 repository tests; removing the GSTIN rule was checked to fail its test; 5 form-logic + 4 form + 2 categories page frontend tests (letting any vendor charge GST was checked to fail 2); browser: Karnataka vendor → CGST + SGST ₹4,500 each on ₹50,000, Maharashtra vendor → IGST ₹9,000, saved and listed; API: no vendor at 18% stored as 0% (₹450), future date → 400, deleting a used category → 409, date filter; taxi expense edited to ₹520 and deleted | `75b93e0` |

## Phase 7: completed tasks

| Task | Verified by | Commit |
|---|---|---|
| 7a, logins and tokens ([ADR 008](decisions/008-jwt-access-and-refresh-tokens.md)): V12 `users`, `organization_members` (ADMIN / ACCOUNTANT / VIEWER), `refresh_tokens` (SHA-256 hashes only). `/api/auth`: `signup` (new organization + its ADMIN + the 9 default expense categories), `login` (bcrypt, same answer for unknown email and wrong password, 5 failures lock for 15 minutes), `refresh` (rotates; a reused token ends every session), `logout`, `me`. Spring Security: every `/api/**` URL except health and these needs a valid token (401 Problem Details otherwise), stateless, HS256 key from `JWT_SECRET`. `CurrentOrganizationProvider` is now an interface read from the token's `org` claim; `finbooks.default-organization-id` removed. Frontend: login and sign-up pages, `AuthProvider` (refresh on page load), Axios interceptor (Bearer header; on 401 refresh once and retry, one shared refresh), `RequireAuth` route guard, top bar with organization, name and Log out. Dev script `docs/setup/join-demo-company.sql`. CI gets a throwaway `JWT_SECRET` | `AuthFlowTest` 10 (removing reuse detection, reading a fixed organization id, and raising the lockout limit were each checked to fail their test); the 8 web-layer test classes now leave the security filters out; 5 API client + 5 sign-up logic + 5 login/guard + 2 provider frontend tests (refreshing per request instead of sharing was checked to fail); live: no token → 401, sign-up → 201 ADMIN with 9 categories, refresh → 200, wrong password → generic 401, login → 200, logout → 204 (throwaway account, deleted after); browser: signed-out visit to /invoices goes to /login, empty login form shows field errors, sign-up page renders | `6ba3e5f` |
| 7b, team and roles ([ADR 009](decisions/009-roles-checked-on-every-request.md)): V13 `organization_invitations` (hash only, 7 days, one open per email, partial unique index). `team` module (`/api/team`: members list, change role, remove; invitations list, create, new link, cancel) with "at least one admin" (organization row locked) and "not your own role". Public `GET /api/auth/invitations/{token}` and `POST .../accept` (new account sets a password; existing account confirms its own); `GET /api/auth/organizations`, `POST /api/auth/switch-organization`. `MembershipCheck` reads the role from the database on every request; `SecurityConfig` rule table (GET any member; changes ADMIN or ACCOUNTANT; team and organization ADMIN). `CurrentOrganizationProvider` and new `CurrentUserProvider` both answered by `security/TokenIdentity`; `SecureTokens` shared by refresh tokens and invitations. Frontend: Team page (role dropdowns, Remove/Leave, invite form with a one-time link box, open invitations with New link / Cancel), `/invite/:token` page, organization switcher and role in the top bar, `usePermissions()` hides New/Save/Delete/Void/Record payment for viewers and disables their form fields | `RoleRulesTest` (every endpoint found through Spring MVC × 3 roles; letting viewers write was checked to fail it), `TeamFlowTest` 7 (invitations for new and existing accounts, used/expired/replaced/cancelled links, removal refused at once, role change applies at once, last admin, other organizations; trusting the token's role and dropping the last-admin rule were each checked to fail); 4 team page + 3 invite page + 2 role-visibility + 2 switcher frontend tests (showing everything to viewers was checked to fail); the 7a login test fixed (it read the URL before the route guard's redirect); live: viewer reads 200, writes 403, invitations 403; promoted → same token writes 201; last admin leaving → 409; removed → 401; browser: invite page (valid and invalid link), Team page as admin, New link box, reload keeps the session, Log out (throwaway accounts, deleted after) | 5d8b67d |

## Phase 8: completed tasks

| Task | Verified by | Commit |
|---|---|---|
| Dashboard and reports ([ADR 010](decisions/010-reports-accrual-sql-totals.md)): `reports` module with plain SQL totals (`NamedParameterJdbcTemplate`), no new tables. `GET /api/dashboard`; `GET /api/reports/profit-and-loss`, `receivables-aging`, `sales-by-customer`, `sales-by-item`, `gst-summary` (periods with both ends included, at most 5 years; India's date and financial year). Frontend: dashboard with 6 cards, a Recharts sales-vs-expenses chart (loaded only on the dashboard, with a table view), overdue and recent-payment lists; `/reports` page with the report and period in the URL, one table definition per report shared by the screen and the CSV export (quoted cells, formula text made safe) | `ReportServiceTest` 8 (every figure to the paisa from hand-worked records: drafts and voids left out, partly paid, first and last day of a period, empty period, aging boundaries 0/1/30/31/61 days, another organization, India's date at 01:00 when UTC is still the day before); counting voids, putting GST in sales, using UTC, moving day 31 into 1-30 and dropping a period's last day were each checked to fail; `ReportControllerTest` 2; `RoleRulesTest` covered the 6 endpoints for all roles; frontend: periods 3, CSV 3, dashboard 3, reports page 4 (a CSV quoting bug and a wrong financial-year month were each checked to fail); live: every dashboard and report figure for Demo Company matched separate SQL sums, bad period 400, no token 401; browser: dashboard, chart tooltip, GST summary, profit and loss, aging (throwaway viewer account, deleted after) | 0fcbb96 |

## Phase 9: completed tasks

| Task | Verified by | Commit |
|---|---|---|
| 9a, ledger core ([ADR 011](decisions/011-double-entry-ledger.md)): V14 `accounts`, `journal_entries`, `journal_lines` with composite organization foreign keys, a deferred balance trigger, no updates or deletes (`purge_organization_ledger` only), and the existing records posted in SQL. `ledger` module: `LedgerService` posts inside the caller's transaction (invoice issue/void, payment record/delete, expense create/edit/delete; reversals dated like the entry they reverse; edits that change no figure post nothing); sign-up and new categories get their accounts; `GET /api/accounts`, `GET /api/accounts/{id}/ledger`, `GET /api/reports/trial-balance`; `common/time/IndianDates` shared with the reports. Frontend: Chart of accounts page, account ledger page (opening balance, running balance, links to the record, reversed marked), trial balance report with an "as of" date | `LedgerFlowTest` 8 (exact lines of every posting rule, reversals, the expense edit rules, category accounts, a mix of events after which the trial balance balances, receivable = unpaid invoices and the ledger's profit = Phase 8's, running balances, and the database refusing an unbalanced, changed, deleted or cross-organization line); skipping the void reversal, posting GST to Sales, sending cash to Bank, reposting every edit and not swapping a reversal were each checked to fail; V14 on the development database: Demo Company's receivable ₹1,30,095, sales ₹1,10,250 and GST match Phase 8; frontend: accounts and ledger pages 2, trial balance 1; live: a sign-up got its 20 accounts, an interstate invoice, a UPI payment and a cash expense gave a balanced trial balance (₹14,800 each side); browser: chart of accounts, receivable ledger, trial balance (throwaway account, deleted after) | `f64204d` |
| 9b ([ADR 012](decisions/012-manual-journals-and-ledger-reports.md)): V15 (`MANUAL_REVERSED`, app accounts always active). `POST/GET /api/journals`, `GET /api/journals/{id}` (any entry), `POST /api/journals/{id}/reverse` (same date, once, manual only); every line a debit or a credit, balanced, active accounts of the organization, never Accounts receivable. `POST /api/accounts`, `PUT /api/accounts/{id}` (code and name; type fixed), activate/deactivate; the app's own accounts refused. Profit and loss now from the ledger (income and expense accounts, manual journals included) and the dashboard's year profit with it; balance sheet as of a date with profit to date in equity. Frontend: manual journals list, new journal form (live totals and difference, posts only when balanced), journal page with reverse, add/edit/deactivate on the chart of accounts, balance sheet report, profit and loss by account | `JournalFlowTest` 7 (lines posted as written, every wrong journal refused with nothing posted, reversal dated like the original and only once, invoice entries not reversed here, another organization's entries not found, added accounts edited/deactivated with the balance kept, the app's own accounts refused by the service and by V15, profit and loss and balance sheet to the paisa with assets = liabilities + equity, the dashboard's profit the same); `LedgerControllerTest` 3 (bad bodies 400 before the service); skipping the balance check, allowing Accounts receivable, allowing an inactive account, reversing twice, leaving profit out of equity, ignoring the period's start and letting app accounts be edited were each checked to fail; frontend: journal form and page 4, chart of accounts add/deactivate 1, balance sheet 1; live: a throwaway sign-up added a Bank loan account (a duplicate code gave 409), posted opening balances (₹55,000) and a loan, an unbalanced journal and one using Accounts receivable gave 400, the loan was reversed (a second reversal gave 409), editing Cash gave 400, and the balance sheet balanced at ₹55,000; browser: journal list, new journal form (difference shown, posted once balanced), reverse, chart of accounts with Edit/Deactivate only on the added account, balance sheet (throwaway account, deleted after) | `c43507f` |

## Phase 10: completed tasks

| Task | Verified by | Commit |
|---|---|---|
| 10a ([ADR 013](decisions/013-one-image-production-profile.md)): root `Dockerfile` (Node build → Maven jar with the React files in `static/` → Java 21 runtime, non-root), `.dockerignore`, `docker-compose.yml` (app + PostgreSQL, secrets from `backend/.env`); `FrontendConfig` (page fallback to `index.html`, year-long cache for hashed assets, `no-cache` for `index.html`); security rules for health and the app's files; `application-prod.properties` (forwarded headers, graceful shutdown, small pool, ECS JSON logs); `PORT`, `DB_URL`, gzip and Actuator liveness/readiness in `application.properties`; `RequestIdFilter`; tests on Testcontainers by default (`-P dev-db` without Docker); CI drops its database service and builds the image | Backend 295/295 on the development database (`-P dev-db`), including `RequestIdFilterTest` 2 (id in logs and header, cleared after, a proxy's safe id kept, a log-injection header replaced); the production jar with the React build inside, run with `prod`: `/`, `/invoices/12` and `/journals/new` serve the app, a missing asset and unknown `/api` paths are not the app, assets cached a year and `index.html` `no-cache`, `/actuator/health` and readiness UP, `/actuator/env` refused, `X-Request-Id` returned and a proxy's kept, JSON log lines; browser: sign-up on the same origin, then a full page reload stays logged in through the refresh cookie (throwaway account, deleted after). CI run 51508266727 green in all four jobs (Testcontainers tests, image build); on the development PC after WSL: 295/295 on Testcontainers in 91 s, `docker compose up` gave a ready app in about 12 s (15 migrations on a fresh database, running as uid 10001, JSON logs, database not published on the host), pages and deep links served, `/actuator/env` refused; stack and its volume removed after | `f6bf538` |
| 10b ([ADR 014](decisions/014-rate-limits-headers-audit-log.md)): `RateLimitFilter` + `TokenBucket` (per address: login 10/min, sign-up 5/h, refresh 30/min, invitations 30 and 10/min; 429 with `Retry-After`); prod reads the client address with Tomcat's RemoteIpValve (`forward-headers-strategy=native`); CSP, HSTS, `Referrer-Policy: no-referrer`, Permissions-Policy; V16 `audit_events` (append-only trigger) and `com.finbooks.audit` (`AuditLog.record` in the caller's transaction, `GET /api/audit-events` for admins) called by invoices, payments, expenses, journals, accounts, team, organization and sign-up; Activity page (admins only in the sidebar); `NightlyCleanup` at 03:30 IST; `SchedulingConfig` | Backend 310/310 on Testcontainers: `RateLimitFilterTest` 4 (burst then one every 6 s, per address and endpoint, idle addresses forgotten, off switch), `ProxyAndHeadersTest` 3 on a real Tomcat (headers, HSTS only behind HTTPS, a made-up `X-Forwarded-For` does not get around the limit), `AuditFlowTest` 4 (who and what newest first, refused or no-op changes leave no row, admins only and own organization, UPDATE refused, no row outside a transaction), `AuditLogTest` 3 (Indian grouping), `NightlyCleanupTest` 1, audit calls checked in the invoice, payment and expense unit tests; mutation checks 12/12 caught (login allowance 11, a bucket that never refills, `framework` proxy strategy, CSP replaced, audit open to every member, audit in its own transaction, audit list across organizations, unchanged settings logged, journal not logged, money grouped in threes, no retention, invitations not cleaned); frontend 133/133 (Activity page 3, Sidebar 3), lint clean, build OK; the production image with `docker compose`: CSP, referrer, permissions and frame headers on every page, HSTS only with `X-Forwarded-Proto: https`, 11th wrong login from one visitor 429 with `Retry-After` while fake addresses in front were ignored and another visitor got 401; browser on the image: sign-up and an added account show on the Activity page (feed layout, readable in a narrow pane), dashboard chart, reports and accounts with no CSP errors in the console, still logged in after the container restarted with a new JWT key (refresh cookie); stack and its volume removed after | `d3773bc` |
| 10c, in the repository ([ADR 015](decisions/015-free-deployment-render-neon.md)): `render.yaml` (free plan, Singapore, deploy after CI passes, liveness health check, database values asked for in Render, `JWT_SECRET` generated by Render, small-machine JVM and lazy-start settings); Dockerfile unpacks the jar and builds a Class Data Sharing archive in a practice start without a database; [docs/deployment.md](deployment.md) (Neon and Render step by step, rollback, failures); `LazyStartupTest` | In Docker at 0.1 CPU and 512 MB: start 267 s → 99 s (JVM and lazy settings) → 69 s with CDS, 279 MB; the archive maps with the free-plan and default JVM settings; on the slow container sign-up, accounts, dashboard, audit log, invoices and profit and loss all answer 200; `LazyStartupTest` 1; backend 311/311 on Testcontainers. Not yet deployed: needs your accounts | `f215235` |
| 10c, live at https://fin-books.onrender.com: the rate limiter reads Cloudflare's `CF-Connecting-IP` on Render (`render.yaml`), because `X-Forwarded-For` names Cloudflare's changing edge servers; `CloudflareClientAddressTest` | Live: all 16 migrations ran on Neon (0 failed); HTTP redirects to HTTPS; HSTS, CSP and the other headers present; the API without a token 401; `/actuator/env` hidden; readiness UP. Before the fix 13 wrong logins in a row were never refused; the new test fails the same way without the setting (401 instead of 429) | `f03236d` |
| 10c, checked live with a temporary probe (PR #1, removed again here): the app sees the visitor's own address behind Cloudflare and Render; 14 quick wrong logins → 429 from the 13th; a forged `CF-Connecting-IP` is refused by Cloudflare (403) and a forged `X-Forwarded-For` entry is ignored. My first live checks used only 11 requests, too few once each takes about 0.7 s and the bucket refills every 6 s | Backend 312/312 | (this commit) |
| 10d ([ADR 017](decisions/017-performance-ledger-paging-indexes-smaller-image.md)): `perf/seed.py` (10k invoices through the API) and `perf/load-test.js` (k6); account ledger paged (`page`, `size` ≤ 500; running balance by a window function; brought/carried forward on the page); every ledger query filters journal lines and entries by organization, V17 `ix_journal_lines_organization_account`; lazy-loaded pages and a vendor file; Dockerfile unpacks the jar in the build stage, `COPY --chown`, Alpine runtime | `EXPLAIN (ANALYZE, BUFFERS)` before and after (small organization's balances 28 ms full scan → 2.6 ms index-only scan); receivable ledger 6,439 lines/1.3 MB/103 ms → 100 lines/46 ms; JS before the first page 147 → 12 KB gzipped (+103 KB vendor, cached); image 832 → 547 MB; start at 0.1 CPU/512 MB with Render's settings ~80 s on both images, 253–260 MB on Alpine; class archive mapped on Alpine; invoice PDF renders on Alpine; k6 with 50 users: 11,203 requests, 0 failed, lists p95 118 ms, reports p95 179 ms; `LedgerFlowTest` paging test (balances across pages, period totals on every page, page past the end, size and page limits) and a ledger page test (brought/carried forward, Next); backend and frontend suites pass | (this commit) |

## UI redesign (PR #3, merged)

| Task | Verified by | Commit |
|---|---|---|
| [ADR 016](decisions/016-themes-and-design-system.md): theme variables and shared component classes in `index.css`; `theme/` (options, provider, context) and `public/theme-init.js`; Appearance page (`/settings/appearance`); grouped collapsible sidebar (icons only under 768 px), top bar with quick create, theme switch and account menu; `Menu` and `Skeleton` components; dashboard cards with icons and links; split-screen auth pages; theme-aware chart colours; table hover and loading fades; report pills in the accent colour | Frontend 140/140 (themeOptions 5, Appearance page 2 new; the 133 before kept passing unchanged), lint clean, build OK; chart palettes checked with the palette validator (light #257de0/#f47230 and dark #338ced/#e76624 on #111a2e: all checks pass); browser on a seeded local stack: dashboard, invoices, invoice, customer form, reports, Appearance, login in light and dark, violet accent, light sidebar, account menu, phone width (375 px) | (this branch) |

## Mobile layout (branch `feat/mobile-ui`)

| Task | Verified by | Commit |
|---|---|---|
| Phone drawer (`MobileNav`: modal dialog, focus moves in, Escape or a tap outside closes it, the page behind does not scroll), menu button and compact "New" button in the top bar; list columns hidden under 768 px, the invoice list as two-line rows, invoice lines as cards, the accounts, team and journal tables fitted; `fieldset { min-width: 0 }` so a wide table scrolls in its own box | `MobileNav.test.jsx` (4); every page measured at 375 px with no sideways page scroll; desktop checked at 1280 px | this branch |

## Production quick wins (main)

| Task | Verified by | Commit |
|---|---|---|
| [ADR 018](decisions/018-backups-error-alerts-uptime-security-scans.md): `.github/workflows/backup.yml` (pg_dump 18, gpg AES-256, 30-day artifact), `codeql.yml`, `dependabot.yml`; Sentry in the backend (`GlobalExceptionHandler` reports 500s; CSP `connect-src` gains only the DSN's host) and the browser (`monitoring.js`, lazy 31 KB, errors only, no personal data); `SENTRY_DSN` as a Docker build argument; Hikari `minimum-idle=0`, `idle-timeout=60s` in `prod`; deployment guide section 3 with set-up and restore steps | Backup dry run on a throwaway PostgreSQL 18 (5,000 rows restored, totals equal, wrong passphrase refused); `ContentSecurityPolicyTest` (8); `monitoring.test.js` (3); the image in Docker: CSP has the Sentry host, DSN built into the page, 0 database connections after a minute of liveness pings, new connection in 28 ms; backend 321/321, frontend 148/148 | 906957d |
| Fix: payments and expenses checked "not in the future" against the server's date (UTC), so between 00:00 and 05:30 in India a payment or expense dated today was refused; both now use India's date (`IndianDates.today(clock)`), like the rest of the app. Found when CI ran at 00:01 India time | `PaymentServiceTest`, `ExpenseServiceTest`: a clock at 00:30 in India accepts today and refuses tomorrow (the payment test fails with the old UTC date); backend 323/323 | this commit |

## Dependencies introduced

| Where | Dependency | Why |
|---|---|---|
| backend | spring-boot-starter-webmvc | REST controllers, Tomcat, Jackson |
| backend | spring-boot-starter-validation | Bean Validation annotations |
| backend | spring-boot-devtools (dev only) | automatic restart |
| backend | spring-boot-starter-data-jpa | Hibernate, Spring Data repositories, HikariCP |
| backend | spring-boot-starter-flyway + flyway-database-postgresql | schema migrations |
| backend | postgresql (runtime) | JDBC driver |
| backend | openpdf 3.0.8 (LGPL 2.1 / MPL 2.0) | invoice PDFs; 3.0.x is the newest line for Java 21 (4.x needs Java 25) |
| backend | sentry-spring-boot-4-starter 8.69 (MIT) | error alerts, only when `SENTRY_DSN` is set (ADR 018) |
| frontend | @sentry/react 11 (MIT) | browser error alerts, loaded lazily on the live site only (ADR 018) |
| backend | spring-boot-starter-security, spring-boot-starter-oauth2-resource-server (Spring Security 7.2, Nimbus JOSE + JWT 10.9) | logins, JWT signing and checking, bcrypt |
| backend | spring-boot-starter-security-test (test) | security test support |
| backend | spring-boot-starter-actuator | health checks for the host (only `health` exposed) |
| backend | testcontainers-postgresql 2.0.5 (test, version from Spring Boot) | a throwaway PostgreSQL in Docker for the tests |
| build | node:24-alpine, eclipse-temurin:21-jdk / 21-jre (Docker images) | build stages and the runtime image |
| backend | Noto Sans font files (SIL Open Font License, `resources/fonts/OFL.txt`) | embedded in PDFs so ₹ can be drawn |
| frontend | react, react-dom | UI library |
| frontend | vite, @vitejs/plugin-react | dev server and build |
| frontend | axios | HTTP client with interceptors |
| frontend | oxlint (dev) | linter |
| frontend | react-router | URL → page routing, links, query-string state |
| frontend | tailwindcss, @tailwindcss/vite (dev) | utility-class styling, generated at build time |
| frontend | recharts | dashboard chart; loaded lazily, only by the dashboard |
| frontend | lucide-react (ISC) | icons; only the ones used are bundled |
| frontend | @fontsource-variable/inter (OFL) | the Inter font, served by the app itself |
| frontend | vitest, jsdom, @testing-library/react, /dom, /user-event, /jest-dom (dev) | component and logic tests in a simulated browser |

## Known issues and technical debt

| Issue | Plan |
|---|---|
| Deleting an item, customer or vendor used on invoices, payments or expenses returns the generic 409 "This change conflicts with existing data." | Give a specific message when invoices exist |
| The invoice pickers list only the first 100 active customers and items | Searchable picker that asks the backend as you type |
| The organization has no address, logo or bank details, so invoices show only its name, GSTIN and state | Add them to the organization profile, then copy them onto invoices like the name |
| The Print button's paper layout was not checked (the PDF is the official copy) | Check, or remove Print in favour of the PDF |
| PDFs are built on each request and not stored | Store them if invoices are emailed or archived (Phase 10) |
| Payments cannot be edited, only deleted and recorded again | Accepted: keeps every change to an invoice's balance a whole record; revisit with an audit trail |
| No advance payments or customer credit: every rupee must be applied to an invoice | Add unapplied amounts / credit notes later |
| The record-payment form lists only the first 100 customers and unpaid invoices; the expense form only the first 100 vendors | Searchable picker, as for invoices |
| Expense amounts are typed before tax; a receipt total that includes GST must be worked back by hand | Add an "amount includes tax" option |
| No receipt attachments on expenses | Needs file storage (Phase 10) |
| An access token stays valid for up to 15 minutes after logout (it cannot be revoked; the refresh token is). Removal from an organization applies at once ([ADR 009](decisions/009-roles-checked-on-every-request.md)) | Accepted ([ADR 008](decisions/008-jwt-access-and-refresh-tokens.md)) |
| Two tabs refreshing at the very same moment look like a reused token and log the user out | Accepted as rare; add a few seconds' grace for a just-replaced token if it shows up |
| Login always opens the user's first organization (the switcher in the top bar changes it) | Remember the last one used, later |
| Invitation links are not emailed: the admin copies and sends them | Email sending (Phase 10) |
| A non-admin cannot leave an organization themselves (an admin removes them) | Add "Leave" for every role if needed |
| Aging is as of today only; no cash-basis view, comparison with the previous period or report PDFs | When needed |
| A financial year is never closed: the balance sheet shows all profit to date in equity | Year-end closing after Phase 10 |
| The report tables have no paging; a business with thousands of customers gets one long table (sales by customer: 111 KB at 1,500 customers) | Paging or top-N with "others" when needed |
| Invoice and customer search (`ILIKE '%text%'`) reads all of an organization's rows: 32 ms at 10,000 invoices | A `pg_trgm` trigram index when organizations get much bigger (ADR 017) |
| No period closing: a reversal can still change a month already reported | Lock periods after Phase 9 |
| Two expense categories created at the very same moment can try the same account code (one gets a 409) | Accepted as rare |
| No password reset, email verification or change-password screen | Needs email sending (Phase 10) |
| Rate-limit counts are kept in memory: a restart forgets them, and several server instances would each count separately | A shared store (Redis, Bucket4j) if the app ever runs on more than one instance |
| If the host's proxy reaches the app from a public address, Tomcat does not trust its `X-Forwarded-For` and every visitor shares one rate limit | Set `server.tomcat.remoteip.internal-proxies` for that host (check in 10c) |
| Not every change is in the audit log: customers, vendors, items, invoice drafts and categories are not logged | Add `auditLog.record` calls if they are needed |
| Mockito "self-attaching" warning when running tests | Configure Mockito as a Java agent when Mockito tests are added |
| Customer pages have no tests of their own | They use the same hooks and components as the vendor pages, which are tested; add customer-specific tests if their behaviour diverges |
| No CORS configuration | Not needed: the image serves pages and API from one address ([ADR 013](decisions/013-one-image-production-profile.md)) |
| The image is 547 MB: the Alpine Java runtime and the class archive (about 100 MB) | A `jlink` runtime could save about 100 MB more ([ADR 017](decisions/017-performance-ledger-paging-indexes-smaller-image.md)) |
| On Render's free plan a sleeping app takes about 2 minutes to answer the first visitor | Accepted to stay free (ADR 015); a GraalVM native image would start in about a second |
| `.env` is found relative to the start folder, so the backend must start from `backend/` | Accepted; documented in docs/development.md |

## Testing status

GitHub Actions ([.github/workflows/ci.yml](../.github/workflows/ci.yml)) runs the backend suite against a fresh PostgreSQL 18, the frontend lint, tests and build, and a check that no `.env` file is tracked, on every push to `main` and every pull request.

| Area | Tests | Status |
|---|---|---|
| Backend | `FinBooksApplicationTests` (context loads, needs PostgreSQL) | ✅ 1/1 passing |
| Backend | `GlobalExceptionHandlerTest` (web layer only, no database) | ✅ 7/7 passing |
| Backend | `OrganizationServiceTest` (Mockito, no Spring) | ✅ 5/5 passing |
| Backend | `OrganizationControllerTest` (web layer, mocked service) | ✅ 3/3 passing |
| Backend | `CustomerServiceTest` (Mockito) | ✅ 9/9 passing |
| Backend | `CustomerControllerTest` (web layer, mocked service) | ✅ 7/7 passing |
| Backend | `CustomerRepositoryTest` (`@DataJpaTest`, real PostgreSQL, rolled back) | ✅ 9/9 passing |
| Backend | `VendorServiceTest`, `VendorControllerTest`, `VendorRepositoryTest` | ✅ 9 + 7 + 8 passing |
| Backend | `ItemServiceTest`, `ItemControllerTest`, `ItemRepositoryTest` | ✅ 12 + 6 + 12 passing |
| Backend | `GstCalculatorTest`, `InvoiceServiceTest`, `InvoiceControllerTest`, `InvoiceRepositoryTest` | ✅ 7 + 30 + 12 + 12 passing |
| Backend | `GstinMatchesStateValidatorTest` (plain Bean Validation, no Spring) | ✅ 4/4 passing |
| Backend | `InvoiceIssueConcurrencyTest` (`@SpringBootTest`, real commits, own organization, cleans up) | ✅ 2/2 passing |
| Backend | `AmountInWordsTest`, `IndianRupeesTest`, `InvoicePdfRendererTest` (plain unit tests; the renderer test reads real PDFs back) | ✅ 16 + 9 + 7 passing |
| Backend | `PaymentServiceTest`, `PaymentControllerTest`, `PaymentRepositoryTest`, `PaymentConcurrencyTest` | ✅ 7 + 6 + 8 + 2 passing |
| Backend | `ExpenseServiceTest`, `ExpenseCategoryServiceTest`, `ExpenseControllerTest`, `ExpenseRepositoryTest` | ✅ 12 + 5 + 6 + 8 passing |
| Backend | `RoleRulesTest` (every endpoint × ADMIN/ACCOUNTANT/VIEWER), `TeamFlowTest` (invitations, removal, role changes, last admin, switching) | ✅ 1 + 7 passing |
| Backend | `AuthFlowTest` (`@SpringBootTest` with the real security filters: no/expired/tampered/foreign token → 401, cross-organization isolation, lockout, refresh rotation and reuse, logout, sign-up rules; own organizations, cleans up) | ✅ 10/10 passing |
| Backend | `ReportServiceTest` (real PostgreSQL, fixed clock, own organizations, cleans up), `ReportControllerTest` | ✅ 8 + 2 passing |
| Backend | `LedgerFlowTest` (real services and commits, own organization, purged after) | ✅ 8/8 passing |
| Backend | `JournalFlowTest` (manual journals, added accounts, profit and loss, balance sheet; real commits, purged after) | ✅ 7/7 passing |
| Backend | `LedgerControllerTest` (request validation) | ✅ 3/3 passing |
| Backend | `RequestIdFilterTest` | ✅ 2/2 passing |
| Backend | `RateLimitFilterTest`, `ProxyAndHeadersTest`, `AuditFlowTest`, `AuditLogTest`, `NightlyCleanupTest` | ✅ 15/15 passing |
| Backend | `LazyStartupTest` | ✅ 1/1 passing |
| Backend | `CloudflareClientAddressTest` | ✅ 1/1 passing |
| **Backend total** | | **✅ 323/323** |
| Frontend | validation, Pagination, vendor list/form, item form logic, item list/form, invoice form logic, invoice list, invoice editor and view, PDF download, payment form logic, record payment, payment view, expense form logic, expense form, expense categories, API client token refresh, sign-up form logic, login and route guard, auth provider, team page, invite page, role visibility, organization switcher, report periods, CSV, dashboard, reports page, chart of accounts, account ledger, manual journals, theme options, Appearance page, ledger paging (`npm test`) | ✅ 148/148 passing |
