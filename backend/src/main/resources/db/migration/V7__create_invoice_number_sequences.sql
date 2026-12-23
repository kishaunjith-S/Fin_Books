-- Invoice numbering: one counter row per organization.
--
-- Issuing an invoice locks this row (SELECT ... FOR UPDATE), uses next_number and adds
-- one, all in the issuing transaction. A second issue in the same organization waits for
-- the lock, then reads the updated number: no duplicates. If the issue fails, the
-- transaction rolls back the counter too: no gaps. (A PostgreSQL SEQUENCE would leave
-- gaps, because a sequence never takes back a number from a failed transaction.)

CREATE TABLE invoice_number_sequences (
    -- One row per organization, created on its first issue.
    organization_id  BIGINT PRIMARY KEY,
    prefix           VARCHAR(10) NOT NULL DEFAULT 'INV-',
    next_number      BIGINT NOT NULL DEFAULT 1,

    CONSTRAINT fk_invoice_number_sequences_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT ck_invoice_number_sequences_next_number_positive CHECK (next_number > 0)
);

-- When an invoice was issued and voided. Together with the status they tell the history.
ALTER TABLE invoices
    ADD COLUMN issued_at TIMESTAMPTZ,
    ADD COLUMN voided_at TIMESTAMPTZ;

-- Every invoice except a draft has been issued.
ALTER TABLE invoices
    ADD CONSTRAINT ck_invoices_issued_at_matches_status
        CHECK ((status = 'DRAFT') = (issued_at IS NULL));

-- voided_at is set exactly when the invoice is void.
ALTER TABLE invoices
    ADD CONSTRAINT ck_invoices_voided_at_matches_status
        CHECK ((status = 'VOID') = (voided_at IS NOT NULL));
