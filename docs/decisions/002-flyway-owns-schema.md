# 002: Flyway owns the schema; Hibernate only validates

Date: 2026-12-16 · Status: Accepted

## Context
Hibernate can create and alter tables from entity classes (`ddl-auto=update`). It guesses: it never drops or renames columns, cannot migrate data, and leaves no record of what changed. Financial data needs exact, reviewable schema changes.

## Decision
- Every schema change is a versioned SQL file run by Flyway (`db/migration/V<n>__<description>.sql`).
- Hibernate runs with `spring.jpa.hibernate.ddl-auto=validate`, so the app refuses to start if entities and tables disagree.
- Applied migrations are never edited; fixes go in a new migration.

## Consequences
- Each change is visible in Git and recorded in `flyway_schema_history`.
- The same migrations build every environment (laptop, tests, production).
- More work than auto-generation: each table change means writing SQL by hand, which is also how the SQL gets learned.
