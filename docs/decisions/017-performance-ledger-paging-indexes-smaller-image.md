# 017: Performance: a paged ledger, organization-scoped ledger queries, lazy pages and a smaller image

Date: 2026-12-24 · Status: Accepted

## Context
Phase 10d asks whether Fin_Books still works with a realistic amount of data. Everything until now was tested with tens of records. The measurements used a local stack seeded through the real API ([perf/seed.py](../../perf/seed.py)):
- **one busy organization:** 10,041 invoices, 24,906 invoice lines, 7,603 payments, 3,034 expenses, 1,506 customers
- **its ledger:** 20,468 journal entries with 56,740 lines
- **two small organizations** next to it

Each page's API call was timed, slow statements were logged by PostgreSQL, and their plans were read with `EXPLAIN (ANALYZE, BUFFERS)`.

## Findings
- **The database was not the bottleneck.** No statement took more than 15 ms, and the existing indexes (every foreign key, and organization plus date on every list) were used.
- **The account ledger had no paging.** The receivable account's ledger for one financial year returned 6,439 lines, 1.3 MB of JSON, taking 103 ms. It grows with every invoice, so a busy business would soon have a ledger page that never loads.
- **The balance queries read every organization's lines.** `totalsAsOf` (chart of accounts, balance sheet, trial balance) joined `journal_lines` by account only. PostgreSQL therefore scanned the whole table, all organizations' lines, to answer for one. That cost 28 ms here, and it would grow with the number of customers of the app, not with the size of the organization asking.
- **The front end shipped every page at once:** one 496 KB file (147 KB gzipped) before the login page could show.
- **The image was 832 MB.** It held the jar twice (copied, then deleted in a later layer), every unpacked file twice (`chown -R` in another layer), and an Ubuntu-based Java runtime.

## Decision
- **Page the account ledger:**
  - `GET /api/accounts/{id}/ledger` takes `page` (default 0) and `size` (default 100, at most 500).
  - A window function (`SUM(...) OVER (ORDER BY date, entry, line)`) adds up the period's debits and credits up to each line in SQL. Every page's running balances are therefore right without sending the lines before it.
  - One small sum gives the period totals and the closing balance, which are the same on every page.
  - The page shows "Brought forward" and "Carried forward" rows, like a bank statement.
  - `reversed` is looked up only for the page's own lines.
- **Organization-scoped ledger queries.** Every ledger query now filters `journal_lines` and `journal_entries` on the organization inside the join. V17 adds `ix_journal_lines_organization_account (organization_id, account_id) INCLUDE (journal_entry_id, debit, credit)`, so a small organization's balances are an index-only scan of its own lines. The busy organization, which owns almost every row, still gets a sequential scan, which is the right plan for it.
- **Lazy pages in the frontend.** Every route is `React.lazy`, with a skeleton while its file loads. React, React Router and Axios go in a separate `vendor` file, which stays cached across deploys because it changes only when they are upgraded.
- **A smaller image:**
  - the jar is unpacked in the build stage
  - the files are copied in already owned by the app user (`COPY --chown`)
  - the runtime is `eclipse-temurin:21-jre-alpine`
  - the class archive (CDS) is still made in the final stage, because it must come from the same Java runtime that runs the app
- **A k6 load test** ([perf/load-test.js](../../perf/load-test.js)) with thresholds: list p95 under 300 ms, report p95 under 800 ms, under 1% failures. It is not run in CI: it needs seeded data and a quiet machine to mean anything.

## Results
| | Before | After |
|---|---|---|
| Receivable ledger, one financial year | 6,439 lines, 1.3 MB, 103 ms | 100 lines a page, 46 ms |
| Balances of a small organization (SQL) | sequential scan of 56,740 lines, 28 ms | index-only scan of 281 lines, 2.6 ms |
| JavaScript before the first page | 147 KB gzipped | 12 KB app + 103 KB vendor (cached across deploys) + 2–7 KB for the page |
| Docker image | 832 MB | 547 MB |
| Start at 0.1 CPU and 512 MB with Render's settings | Ubuntu 86 s and 80 s, 281–382 MB | Alpine 81 s and 79 s, 253–260 MB |

**k6, 50 people at once for 100 s (local PC, after the changes):**
- 11,203 requests at 110 a second, none failed
- lists: median 17 ms, p95 118 ms
- reports: median 63 ms, p95 179 ms

Invoice PDFs render the same on Alpine, ₹ included, because their fonts are embedded.

## Consequences
- The ledger API's response has new fields (`pageOpeningBalance`, `page`, `size`, `totalLines`, `totalPages`). The only client is our own frontend, changed in the same commit.
- Searching invoices and customers (`ILIKE '%text%'`) still reads all of an organization's rows: 32 ms at 10,000 invoices. A trigram index (`pg_trgm`) would fix it when organizations get much bigger. It is left out for now because it needs a database extension on every environment.
- The start time on Render stays about 70–80 s from sleep, set by the 0.1 CPU. The remaining option is a GraalVM native image, a bigger change than this phase.
- A smaller runtime built with `jlink` could save about another 100 MB. It is not done: a missing Java module would only show up at run time, and the image size no longer limits anything on the free plan.
