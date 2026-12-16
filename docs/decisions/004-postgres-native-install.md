# 004: PostgreSQL installed natively; Docker deferred to Phase 10

Date: 2026-12-14 · Status: Accepted

## Context
PostgreSQL can run in a Docker container (reproducible, one command) or as a normal Windows install (comes with pgAdmin, fewer new concepts at once).

## Decision
Install PostgreSQL 18 with the Windows installer, including pgAdmin 4. Docker and Docker Compose come in Phase 10, when the whole app is packaged for deployment.

## Consequences
- pgAdmin makes tables and Flyway results easy to inspect while learning.
- Setup is manual on each machine; [setup/create-database.sql](../setup/create-database.sql) and the README keep it short.
- The application code is the same either way: it only knows host, port, database, user and password.
