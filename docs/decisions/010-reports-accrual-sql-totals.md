# 010: Reports count sales when invoiced, and add up in SQL

Date: 2026-12-23 · Status: Accepted

## Context
Phase 8 adds a dashboard and five reports: profit and loss, receivables aging, sales by customer, sales by item and a GST summary. Two choices shape every figure: **when** a sale counts, and **where** the adding up happens.

## Decision
- **Accrual basis.** A sale counts on its invoice date once the invoice is issued, paid or not (statuses ISSUED, PARTIALLY_PAID, PAID). Drafts are not sales yet; voided invoices never were. This is how businesses report, and it matches GST, which is due when you invoice. Cash received is shown separately, by payment date.
- **Before GST.** Sales and expenses are the amounts before tax: GST is collected for the government, not income. Receivables and balances include GST, because that is what customers owe.
- **Profit = sales − expenses.** A simple version until the double-entry ledger (Phase 9) gives a real profit and loss.
- **Totals are worked out by PostgreSQL** (`SUM ... GROUP BY`, `date_trunc('month', ...)`, `FILTER` for the aging buckets) in `reports/ReportRepository`, using `NamedParameterJdbcTemplate` rather than JPA: these are read-only sums, not entities. Every query starts with `organization_id = :org`, and the existing `(organization_id, date)` indexes cover the date ranges, so no new index or migration was needed.
- **Dates are Indian dates.** "Today" is taken in `Asia/Kolkata`; the financial year runs 1 April to 31 March. A period includes both its first and last day, and may cover at most 5 years.
- **Aging is as of today only.** Amounts paid are stored as they are now, not as they were on an earlier date.
- **CSV is built in the browser** from the same table the screen shows, so the two cannot disagree. Text that looks like a spreadsheet formula is prefixed with `'`.

## Consequences
- Reports stay fast as data grows: only a few total rows leave the database.
- The SQL is checked by `ReportServiceTest` against hand-worked figures in a real database (drafts, voids, partly paid invoices, first and last days of a period, empty periods, aging boundaries, another organization's data, India's date vs UTC's).
- No cash-basis view, comparison periods, report PDFs or balance sheet yet (the balance sheet needs the Phase 9 ledger).
