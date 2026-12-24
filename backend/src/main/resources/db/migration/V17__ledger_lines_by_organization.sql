-- Phase 10d: the ledger's balance queries read only one organization's lines.
--
-- The chart of accounts, the balance sheet and the trial balance add up every line of an
-- organization (LedgerQueries.totalsAsOf). With only ix_journal_lines_account_id, PostgreSQL
-- read the whole journal_lines table, every organization's lines, to answer one of them.
-- Measured on 10k invoices (56,740 lines) in one busy organization: a small organization's
-- balances went from a full scan (28 ms) to an index-only scan of its own 281 lines (2.6 ms).
--
-- INCLUDE puts debit, credit and the entry id in the index itself, so the sums never visit
-- the table ("index-only scan"). The busy organization still gets a sequential scan, which is
-- the right plan when one organization owns almost every row.
CREATE INDEX ix_journal_lines_organization_account
    ON journal_lines (organization_id, account_id) INCLUDE (journal_entry_id, debit, credit);
