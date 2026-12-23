-- Phase 9a: the double-entry ledger (ADR 011).
--
-- accounts        the chart of accounts of each organization
-- journal_entries one financial event (an invoice issued, a payment received, ...)
-- journal_lines   its debits and credits; in every entry, total debits = total credits
--
-- Entries are never changed: a mistake is corrected with a reversing entry.

-- 1. Accounts ------------------------------------------------------------------------------

CREATE TABLE accounts (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id      BIGINT NOT NULL,
    code                 VARCHAR(10) NOT NULL,
    name                 VARCHAR(100) NOT NULL,
    type                 VARCHAR(10) NOT NULL,
    -- Accounts the app posts to by itself (CASH, RECEIVABLE, SALES, ...); NULL for others.
    system_key           VARCHAR(20),
    -- The expense account of one expense category (renamed and deleted with it).
    expense_category_id  BIGINT,
    active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_accounts_organization
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_accounts_expense_category
        FOREIGN KEY (expense_category_id) REFERENCES expense_categories (id) ON DELETE RESTRICT,
    CONSTRAINT ck_accounts_type CHECK (type IN ('ASSET', 'LIABILITY', 'EQUITY', 'INCOME', 'EXPENSE')),
    CONSTRAINT ck_accounts_code_format CHECK (code ~ '^[0-9]{3,10}$'),
    CONSTRAINT ck_accounts_name_not_blank CHECK (length(trim(name)) > 0),
    -- A category's account is an expense account, and is never also a system account.
    CONSTRAINT ck_accounts_category_account_is_expense
        CHECK (expense_category_id IS NULL OR (type = 'EXPENSE' AND system_key IS NULL)),
    -- For the composite foreign key from journal_lines (the line's account is in its organization).
    CONSTRAINT uq_accounts_id_organization UNIQUE (id, organization_id)
);

CREATE UNIQUE INDEX uq_accounts_organization_id_code ON accounts (organization_id, code);
CREATE UNIQUE INDEX uq_accounts_organization_id_system_key ON accounts (organization_id, system_key)
    WHERE system_key IS NOT NULL;
CREATE UNIQUE INDEX uq_accounts_expense_category_id ON accounts (expense_category_id)
    WHERE expense_category_id IS NOT NULL;

-- 2. Journal entries and lines --------------------------------------------------------------

CREATE TABLE journal_entries (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id    BIGINT NOT NULL,
    entry_date         DATE NOT NULL,
    kind               VARCHAR(20) NOT NULL,
    -- The invoice, payment or expense it records. No foreign key: a deleted payment's
    -- entries stay (with their reversal) as history.
    source_id          BIGINT,
    description        VARCHAR(200) NOT NULL,
    -- Set on a reversing entry: the entry it cancels.
    reverses_entry_id  BIGINT,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_journal_entries_organization
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_journal_entries_reverses
        FOREIGN KEY (reverses_entry_id) REFERENCES journal_entries (id) ON DELETE RESTRICT,
    CONSTRAINT ck_journal_entries_kind CHECK (kind IN ('INVOICE_ISSUED', 'INVOICE_VOIDED', 'PAYMENT_RECEIVED',
        'PAYMENT_DELETED', 'EXPENSE_RECORDED', 'EXPENSE_REVERSED', 'MANUAL')),
    CONSTRAINT ck_journal_entries_source CHECK ((kind = 'MANUAL') = (source_id IS NULL)),
    CONSTRAINT ck_journal_entries_reversal_kinds
        CHECK ((kind IN ('INVOICE_VOIDED', 'PAYMENT_DELETED', 'EXPENSE_REVERSED')) = (reverses_entry_id IS NOT NULL)),
    CONSTRAINT uq_journal_entries_id_organization UNIQUE (id, organization_id)
);

-- An entry is reversed at most once.
CREATE UNIQUE INDEX uq_journal_entries_reverses_entry_id ON journal_entries (reverses_entry_id)
    WHERE reverses_entry_id IS NOT NULL;
-- Reports by date, and "the entry of invoice 12".
CREATE INDEX ix_journal_entries_organization_id_entry_date ON journal_entries (organization_id, entry_date);
CREATE INDEX ix_journal_entries_organization_id_kind_source_id ON journal_entries (organization_id, kind, source_id);

CREATE TABLE journal_lines (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    journal_entry_id  BIGINT NOT NULL,
    organization_id   BIGINT NOT NULL,
    line_number       SMALLINT NOT NULL,
    account_id        BIGINT NOT NULL,
    debit             NUMERIC(15, 2) NOT NULL DEFAULT 0,
    credit            NUMERIC(15, 2) NOT NULL DEFAULT 0,

    -- Both foreign keys include organization_id, so a line can only join an entry and an
    -- account of one and the same organization.
    CONSTRAINT fk_journal_lines_entry FOREIGN KEY (journal_entry_id, organization_id)
        REFERENCES journal_entries (id, organization_id) ON DELETE RESTRICT,
    CONSTRAINT fk_journal_lines_account FOREIGN KEY (account_id, organization_id)
        REFERENCES accounts (id, organization_id) ON DELETE RESTRICT,
    CONSTRAINT uq_journal_lines_entry_line_number UNIQUE (journal_entry_id, line_number),
    CONSTRAINT ck_journal_lines_line_number_positive CHECK (line_number > 0),
    -- Each line is either a debit or a credit, of more than zero.
    CONSTRAINT ck_journal_lines_debit_or_credit
        CHECK ((debit > 0 AND credit = 0) OR (credit > 0 AND debit = 0))
);

CREATE INDEX ix_journal_lines_account_id ON journal_lines (account_id);

-- 3. Guards ---------------------------------------------------------------------------------

-- Every entry balances (debits = credits) and has at least two lines. Checked at COMMIT
-- (a deferred constraint trigger), because an entry's lines are inserted one by one and
-- only balance once all are in.
CREATE FUNCTION check_journal_entry_balances() RETURNS trigger AS $$
DECLARE
    entry_id BIGINT;
    debits NUMERIC;
    credits NUMERIC;
    line_count INT;
BEGIN
    -- NEW is a journal_entries row or a journal_lines row; only the right field is read.
    IF TG_TABLE_NAME = 'journal_entries' THEN
        entry_id := NEW.id;
    ELSE
        entry_id := NEW.journal_entry_id;
    END IF;
    SELECT COALESCE(SUM(debit), 0), COALESCE(SUM(credit), 0), COUNT(*)
      INTO debits, credits, line_count
      FROM journal_lines WHERE journal_entry_id = entry_id;
    IF line_count < 2 THEN
        RAISE EXCEPTION 'Journal entry % has % line(s); it needs at least two', entry_id, line_count
            USING ERRCODE = 'check_violation';
    END IF;
    IF debits <> credits THEN
        RAISE EXCEPTION 'Journal entry % does not balance: debits %, credits %', entry_id, debits, credits
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER tr_journal_entries_balance
    AFTER INSERT ON journal_entries DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_journal_entry_balances();

CREATE CONSTRAINT TRIGGER tr_journal_lines_balance
    AFTER INSERT ON journal_lines DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_journal_entry_balances();

-- Entries and lines are never changed or deleted. The one exception is
-- purge_organization_ledger() below, which removes a whole organization's ledger.
CREATE FUNCTION forbid_ledger_changes() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' AND current_setting('finbooks.ledger_purge', true) = 'on' THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'Ledger entries cannot be changed or deleted; post a reversing entry instead'
        USING ERRCODE = 'restrict_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER tr_journal_entries_immutable BEFORE UPDATE OR DELETE ON journal_entries
    FOR EACH ROW EXECUTE FUNCTION forbid_ledger_changes();
CREATE TRIGGER tr_journal_lines_immutable BEFORE UPDATE OR DELETE ON journal_lines
    FOR EACH ROW EXECUTE FUNCTION forbid_ledger_changes();

-- Deletes an organization's whole ledger (lines, entries, accounts), for removing the
-- organization itself; the tests use it to clean up. The setting lasts until the end of
-- the calling transaction only.
CREATE FUNCTION purge_organization_ledger(org BIGINT) RETURNS void AS $$
BEGIN
    PERFORM set_config('finbooks.ledger_purge', 'on', true);
    DELETE FROM journal_lines WHERE organization_id = org;
    DELETE FROM journal_entries WHERE organization_id = org AND reverses_entry_id IS NOT NULL;
    DELETE FROM journal_entries WHERE organization_id = org;
    DELETE FROM accounts WHERE organization_id = org;
    PERFORM set_config('finbooks.ledger_purge', 'off', true);
END;
$$ LANGUAGE plpgsql;

-- 4. Accounts for existing organizations ----------------------------------------------------
-- The same chart that LedgerService.createDefaultAccounts gives a new organization.

INSERT INTO accounts (organization_id, code, name, type, system_key)
SELECT o.id, s.code, s.name, s.type, s.system_key
FROM organizations o
CROSS JOIN (VALUES
    ('CASH',          '1000', 'Cash',                'ASSET'),
    ('BANK',          '1010', 'Bank',                'ASSET'),
    ('RECEIVABLE',    '1100', 'Accounts receivable', 'ASSET'),
    ('INPUT_CGST',    '1200', 'Input CGST',          'ASSET'),
    ('INPUT_SGST',    '1210', 'Input SGST',          'ASSET'),
    ('INPUT_IGST',    '1220', 'Input IGST',          'ASSET'),
    ('OUTPUT_CGST',   '2100', 'Output CGST',         'LIABILITY'),
    ('OUTPUT_SGST',   '2110', 'Output SGST',         'LIABILITY'),
    ('OUTPUT_IGST',   '2120', 'Output IGST',         'LIABILITY'),
    ('OWNER_CAPITAL', '3000', 'Owner''s capital',    'EQUITY'),
    ('SALES',         '4000', 'Sales',               'INCOME')
) AS s (system_key, code, name, type);

-- One expense account per category: 5000, 5010, 5020, ... in the order they were made.
INSERT INTO accounts (organization_id, code, name, type, expense_category_id)
SELECT organization_id, (5000 + 10 * (row_number() OVER (PARTITION BY organization_id ORDER BY id) - 1))::text,
       name, 'EXPENSE', id
FROM expense_categories;

-- 5. Post what already happened -------------------------------------------------------------
-- The same rules as the Java code. A reversal is dated like the entry it reverses (it says
-- "this never happened"); created_at keeps when it was made.

-- Invoices issued (including those voided since), unless their total is zero.
INSERT INTO journal_entries (organization_id, entry_date, kind, source_id, description, created_at)
SELECT organization_id, invoice_date, 'INVOICE_ISSUED', id,
       'Invoice ' || invoice_number || ' to ' || customer_name, issued_at
FROM invoices
WHERE status <> 'DRAFT' AND total > 0;

INSERT INTO journal_lines (journal_entry_id, organization_id, line_number, account_id, debit, credit)
SELECT e.id, e.organization_id, row_number() OVER (PARTITION BY e.id ORDER BY v.position), a.id, v.debit, v.credit
FROM journal_entries e
JOIN invoices i ON e.kind = 'INVOICE_ISSUED' AND i.id = e.source_id
CROSS JOIN LATERAL (VALUES
    (1, 'RECEIVABLE',  i.total, 0::numeric),
    (2, 'SALES',       0,       i.subtotal),
    (3, 'OUTPUT_CGST', 0,       i.cgst_amount),
    (4, 'OUTPUT_SGST', 0,       i.sgst_amount),
    (5, 'OUTPUT_IGST', 0,       i.igst_amount)
) AS v (position, system_key, debit, credit)
JOIN accounts a ON a.organization_id = e.organization_id AND a.system_key = v.system_key
WHERE v.debit > 0 OR v.credit > 0;

-- Payments received: into Cash for cash payments, Bank for the rest.
INSERT INTO journal_entries (organization_id, entry_date, kind, source_id, description, created_at)
SELECT p.organization_id, p.payment_date, 'PAYMENT_RECEIVED', p.id, 'Payment from ' || c.display_name, p.created_at
FROM payments p JOIN customers c ON c.id = p.customer_id;

INSERT INTO journal_lines (journal_entry_id, organization_id, line_number, account_id, debit, credit)
SELECT e.id, e.organization_id, v.position, a.id, v.debit, v.credit
FROM journal_entries e
JOIN payments p ON e.kind = 'PAYMENT_RECEIVED' AND p.id = e.source_id
CROSS JOIN LATERAL (VALUES
    (1, CASE WHEN p.mode = 'CASH' THEN 'CASH' ELSE 'BANK' END, p.amount, 0::numeric),
    (2, 'RECEIVABLE', 0, p.amount)
) AS v (position, system_key, debit, credit)
JOIN accounts a ON a.organization_id = e.organization_id AND a.system_key = v.system_key;

-- Expenses: the category's account and the GST paid, against Cash or Bank.
INSERT INTO journal_entries (organization_id, entry_date, kind, source_id, description, created_at)
SELECT x.organization_id, x.expense_date, 'EXPENSE_RECORDED', x.id,
       left('Expense: ' || ec.name || COALESCE(' - ' || x.description, ''), 200), x.created_at
FROM expenses x JOIN expense_categories ec ON ec.id = x.category_id;

INSERT INTO journal_lines (journal_entry_id, organization_id, line_number, account_id, debit, credit)
SELECT e.id, e.organization_id, row_number() OVER (PARTITION BY e.id ORDER BY v.position), a.id, v.debit, v.credit
FROM journal_entries e
JOIN expenses x ON e.kind = 'EXPENSE_RECORDED' AND x.id = e.source_id
CROSS JOIN LATERAL (VALUES
    (1, NULL,         x.amount,      0::numeric),
    (2, 'INPUT_CGST', x.cgst_amount, 0),
    (3, 'INPUT_SGST', x.sgst_amount, 0),
    (4, 'INPUT_IGST', x.igst_amount, 0),
    (5, CASE WHEN x.mode = 'CASH' THEN 'CASH' ELSE 'BANK' END, 0, x.total)
) AS v (position, system_key, debit, credit)
JOIN accounts a ON a.organization_id = e.organization_id
    AND (a.system_key = v.system_key OR (v.system_key IS NULL AND a.expense_category_id = x.category_id))
WHERE v.debit > 0 OR v.credit > 0;

-- Voided invoices: a reversal of their issue entry, with debits and credits swapped.
INSERT INTO journal_entries (organization_id, entry_date, kind, source_id, description, reverses_entry_id, created_at)
SELECT e.organization_id, e.entry_date, 'INVOICE_VOIDED', i.id, 'Invoice ' || i.invoice_number || ' voided', e.id,
       i.voided_at
FROM journal_entries e JOIN invoices i ON e.kind = 'INVOICE_ISSUED' AND i.id = e.source_id
WHERE i.status = 'VOID';

INSERT INTO journal_lines (journal_entry_id, organization_id, line_number, account_id, debit, credit)
SELECT r.id, r.organization_id, l.line_number, l.account_id, l.credit, l.debit
FROM journal_entries r JOIN journal_lines l ON l.journal_entry_id = r.reverses_entry_id
WHERE r.kind = 'INVOICE_VOIDED';

-- Check every entry now, inside this migration, rather than at its commit.
SET CONSTRAINTS ALL IMMEDIATE;
