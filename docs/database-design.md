# Fin_Books Database Design

Last updated: 2026-12-16 (end of Phase 1)

## 1. Current state

| Item | Value |
|---|---|
| Server | PostgreSQL 18, local Windows service, port 5432 |
| Database | `fin_books` (UTF8), owned by `finbooks_app` |
| App login | `finbooks_app` (not a superuser) |
| Tables | `flyway_schema_history` only (created by Flyway) |
| Migrations | none yet; the first arrives with `organizations` in Phase 3 |

Setup script: [setup/create-database.sql](setup/create-database.sql).

## 2. How the schema changes

- Every change is a Flyway migration in `backend/src/main/resources/db/migration/`.
- File names: `V<number>__<description>.sql`, for example `V1__create_organizations.sql`. Two underscores after the number.
- **Never edit a migration that has already run.** Flyway stores a checksum of each applied file and refuses to start if it changes. To fix something, add a new migration.
- Hibernate runs with `spring.jpa.hibernate.ddl-auto=validate`: it never creates or alters tables, it only checks that entities match them.

Why not let Hibernate generate tables: see [ADR 002](decisions/002-flyway-owns-schema.md).

## 3. Conventions (proposed; confirm when Phase 3 starts)

| Topic | Convention | Reason |
|---|---|---|
| Table names | plural, snake_case: `customers`, `invoice_items` | common PostgreSQL style |
| Column names | snake_case: `created_at`, `organization_id` | Hibernate maps `createdAt` → `created_at` by default |
| Primary keys | `id BIGINT GENERATED ALWAYS AS IDENTITY` | simple, fast, ordered; revisit if public IDs are needed |
| Foreign keys | `<table_singular>_id`, always with a real `FOREIGN KEY` constraint | the database rejects orphan rows |
| Tenant column | `organization_id BIGINT NOT NULL REFERENCES organizations(id)` on every business table | [ADR 003](decisions/003-organization-id-from-phase-3.md) |
| Per-organization uniqueness | composite unique keys, e.g. `UNIQUE (organization_id, invoice_number)` | two organizations may both have INV-0001 |
| Money | `NUMERIC(15,2)` ↔ Java `BigDecimal` | exact decimal; never `REAL`/`DOUBLE` |
| Tax rates | `NUMERIC(5,2)` (e.g. 18.00) | |
| Quantities | `NUMERIC(12,3)` | allows fractional units (kg, hours) |
| Timestamps | `TIMESTAMPTZ`, columns `created_at`, `updated_at` | stored in UTC, shown in local time by the frontend |
| Business dates | `DATE` (invoice date, due date) | a date, not a moment |
| Status values | `VARCHAR` + `CHECK` constraint, mapped to a Java enum | readable in SQL, safe to reorder the enum |
| Deleting records | prefer status changes (Void) or soft delete for financial records | accounting history must not disappear |

## 4. Planned tables by phase

| Phase | Tables |
|---|---|
| 3 | `organizations`, `customers`, `vendors` |
| 5 | `items`, `invoices`, `invoice_items`, invoice number sequences |
| 6 | `payments`, `payment_allocations`, `expenses`, `expense_categories` |
| 7 | `users`, roles / memberships |
| 9 | `accounts` (chart of accounts), `journal_entries`, `journal_lines` |

Each table will be designed here (columns, keys, constraints, indexes, cascade rules) before its entity is written.
