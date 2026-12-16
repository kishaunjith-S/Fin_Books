# 003: Add organization_id to business tables from Phase 3

Date: 2026-12-14 · Status: Accepted

## Context
The roadmap adds organization-level isolation in Phase 7 (security), but customers, invoices, payments and expenses are built in Phases 3–6. Adding `organization_id` afterwards would mean a migration on every table and rewriting every query.

## Decision
- Create the `organizations` table at the start of Phase 3.
- Every business table gets `organization_id NOT NULL` with a foreign key from day one, and every query filters by it.
- Until login exists, the backend uses one seeded default organization.
- In Phase 7 the organization comes from the authenticated user's JWT instead. The organization is never taken from the request body.

## Consequences
- Phase 7 changes only where the organization ID comes from, not the schema or queries.
- Slightly more code early (an extra column, filter and test per table).
- Uniqueness rules are per organization, e.g. `UNIQUE (organization_id, invoice_number)`.
