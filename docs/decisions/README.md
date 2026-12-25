# Architecture Decision Records

One short file per significant decision: the context, what we chose, and what it costs. When a decision changes, add a new record that supersedes the old one instead of rewriting history.

| # | Decision | Status |
|---|---|---|
| [001](001-modular-monolith.md) | Modular monolith, not microservices | Accepted |
| [002](002-flyway-owns-schema.md) | Flyway owns the schema; Hibernate only validates | Accepted |
| [003](003-organization-id-from-phase-3.md) | Add `organization_id` to business tables from Phase 3 | Accepted |
| [004](004-postgres-native-install.md) | PostgreSQL installed natively; Docker deferred to Phase 10 | Accepted |
| [005](005-vite-proxy-instead-of-cors.md) | Vite dev proxy instead of CORS configuration | Accepted |
| [006](006-spring-boot-4.md) | Spring Boot 4.2 instead of 3.5 | Accepted |
| [007](007-problem-details-error-format.md) | RFC 9457 Problem Details as the API error format | Accepted |
| [008](008-jwt-access-and-refresh-tokens.md) | Short-lived JWT access tokens plus rotating refresh tokens | Accepted (roles: see 009) |
| [009](009-roles-checked-on-every-request.md) | Roles checked against the database on every request; invitation links | Accepted |
| [010](010-reports-accrual-sql-totals.md) | Reports count sales when invoiced, before GST, and add up in SQL | Accepted |
| [011](011-double-entry-ledger.md) | Double-entry ledger posted by the services; corrections only by reversing entries | Accepted |
| [012](012-manual-journals-and-ledger-reports.md) | Manual journals, accounts people add, and profit and loss and balance sheet from the ledger | Accepted |
| [013](013-one-image-production-profile.md) | One Docker image serving pages and API, a production profile, tests on Testcontainers | Accepted |
| [014](014-rate-limits-headers-audit-log.md) | Per-address rate limits, CSP and HSTS, an append-only audit log, nightly clean-up | Accepted |
| [015](015-free-deployment-render-neon.md) | Free deployment on Render and Neon, fast starts on 0.1 CPU (CDS) | Accepted |
| [016](016-themes-and-design-system.md) | Themes (light/dark, accent, density, sidebar) as CSS variables; shared button, input and card classes | Accepted |
| [017](017-performance-ledger-paging-indexes-smaller-image.md) | Performance at 10k invoices: paged ledger, organization-scoped ledger queries (V17), lazy pages, a 547 MB Alpine image, k6 | Accepted |
| [018](018-backups-error-alerts-uptime-security-scans.md) | Nightly encrypted backups, Sentry error alerts, an uptime monitor (with the pool emptying when idle to protect Neon's free hours), Dependabot and CodeQL |
