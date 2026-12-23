-- Customer payments, and how each payment is split across that customer's invoices.
--
-- One payment (e.g. one ₹50,000 bank transfer) can pay several invoices, so the money is
-- recorded once in "payments" and its split in "payment_allocations":
--   payment 7: ₹50,000  ->  INV-000001 ₹30,000, INV-000002 ₹15,000, INV-000004 ₹5,000
-- Payments are never edited: to correct one, delete it and record it again.

CREATE TABLE payments (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id  BIGINT NOT NULL,

    -- RESTRICT: a customer with payments cannot be deleted (deactivate instead).
    customer_id      BIGINT NOT NULL,

    payment_date     DATE NOT NULL,
    amount           NUMERIC(15, 2) NOT NULL,
    mode             VARCHAR(15) NOT NULL,

    -- UTR of a bank transfer or UPI payment, or a cheque number.
    reference        VARCHAR(50),
    notes            VARCHAR(500),

    -- No updated_at: a payment never changes after it is recorded.
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_payments_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payments_customer_id
        FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE RESTRICT,

    CONSTRAINT ck_payments_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_payments_mode CHECK (mode IN ('CASH', 'BANK_TRANSFER', 'UPI', 'CHEQUE', 'CARD'))
);

-- The payment list: one organization's payments, newest first.
CREATE INDEX ix_payments_organization_id_payment_date ON payments (organization_id, payment_date DESC);
-- Foreign keys are not indexed by PostgreSQL itself (see ix_invoices_customer_id).
CREATE INDEX ix_payments_customer_id ON payments (customer_id);


CREATE TABLE payment_allocations (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- No organization_id: read only through its payment, which has one.
    -- CASCADE: deleting a payment deletes its split.
    payment_id  BIGINT NOT NULL,

    -- RESTRICT: an invoice that received money cannot be deleted. (Only drafts can be
    -- deleted anyway, and drafts never receive money.)
    invoice_id  BIGINT NOT NULL,

    amount      NUMERIC(15, 2) NOT NULL,

    CONSTRAINT fk_payment_allocations_payment_id
        FOREIGN KEY (payment_id) REFERENCES payments (id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_allocations_invoice_id
        FOREIGN KEY (invoice_id) REFERENCES invoices (id) ON DELETE RESTRICT,

    -- One share per invoice per payment.
    CONSTRAINT uq_payment_allocations_payment_id_invoice_id UNIQUE (payment_id, invoice_id),
    CONSTRAINT ck_payment_allocations_amount_positive CHECK (amount > 0)
);

-- "Which payments paid this invoice?" (the invoice page), and the foreign key check.
CREATE INDEX ix_payment_allocations_invoice_id ON payment_allocations (invoice_id);


-- How much of each invoice has been paid. Stored (not summed on every read) so lists,
-- the overdue check and the dashboard need no extra queries; the service changes it in
-- the same transaction as the allocations, with the invoice row locked.
ALTER TABLE invoices ADD COLUMN amount_paid NUMERIC(15, 2) NOT NULL DEFAULT 0;

ALTER TABLE invoices
    ADD CONSTRAINT ck_invoices_amount_paid_range CHECK (amount_paid >= 0 AND amount_paid <= total);

-- The status always agrees with the money:
--   nothing paid -> DRAFT, ISSUED or VOID (a void invoice must have no payments left)
--   part paid    -> PARTIALLY_PAID
--   all paid     -> PAID
ALTER TABLE invoices
    ADD CONSTRAINT ck_invoices_status_matches_amount_paid CHECK (
        (status IN ('DRAFT', 'ISSUED', 'VOID') AND amount_paid = 0)
        OR (status = 'PARTIALLY_PAID' AND amount_paid > 0 AND amount_paid < total)
        OR (status = 'PAID' AND amount_paid > 0 AND amount_paid = total)
    );
