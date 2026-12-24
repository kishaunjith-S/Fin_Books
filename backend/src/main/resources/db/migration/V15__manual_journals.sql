-- Phase 9b: manual journals and accounts the organization adds itself (ADR 011).
--
-- A manual journal is a journal entry of kind MANUAL with no source record. It is
-- corrected like every other entry: with a reversing entry, here of kind MANUAL_REVERSED.
-- These are constraint changes only: no journal row is touched.

ALTER TABLE journal_entries DROP CONSTRAINT ck_journal_entries_kind;
ALTER TABLE journal_entries ADD CONSTRAINT ck_journal_entries_kind CHECK (kind IN ('INVOICE_ISSUED',
    'INVOICE_VOIDED', 'PAYMENT_RECEIVED', 'PAYMENT_DELETED', 'EXPENSE_RECORDED', 'EXPENSE_REVERSED', 'MANUAL',
    'MANUAL_REVERSED'));

ALTER TABLE journal_entries DROP CONSTRAINT ck_journal_entries_source;
ALTER TABLE journal_entries ADD CONSTRAINT ck_journal_entries_source
    CHECK ((kind IN ('MANUAL', 'MANUAL_REVERSED')) = (source_id IS NULL));

ALTER TABLE journal_entries DROP CONSTRAINT ck_journal_entries_reversal_kinds;
ALTER TABLE journal_entries ADD CONSTRAINT ck_journal_entries_reversal_kinds
    CHECK ((kind IN ('INVOICE_VOIDED', 'PAYMENT_DELETED', 'EXPENSE_REVERSED', 'MANUAL_REVERSED'))
        = (reverses_entry_id IS NOT NULL));

-- The app posts to system accounts and category accounts by itself, so they stay active.
ALTER TABLE accounts ADD CONSTRAINT ck_accounts_app_accounts_active
    CHECK (active OR (system_key IS NULL AND expense_category_id IS NULL));

-- Manual journals listed newest first.
CREATE INDEX ix_journal_entries_manual ON journal_entries (organization_id, entry_date DESC, id DESC)
    WHERE kind IN ('MANUAL', 'MANUAL_REVERSED');
