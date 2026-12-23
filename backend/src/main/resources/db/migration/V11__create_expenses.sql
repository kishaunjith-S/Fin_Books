-- Expenses: money the business has spent and already paid (rent, a laptop, a taxi).
-- Phase 9 turns each category into an expense account in the chart of accounts.

-- Categories are per organization, so each business can name its own.
CREATE TABLE expense_categories (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id  BIGINT NOT NULL,
    name             VARCHAR(60) NOT NULL,

    -- A deactivated category keeps its expenses but is not offered for new ones.
    active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_expense_categories_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT ck_expense_categories_name_not_blank CHECK (length(trim(name)) > 0)
);

-- "Travel" and "travel" are the same category.
CREATE UNIQUE INDEX uq_expense_categories_organization_id_name
    ON expense_categories (organization_id, lower(name));

-- Every existing organization starts with the usual categories.
-- Organizations created later (sign-up, Phase 7) must be given the same list.
INSERT INTO expense_categories (organization_id, name)
SELECT o.id, c.name
FROM organizations o
CROSS JOIN (VALUES ('Rent'), ('Salaries'), ('Travel'), ('Office supplies'), ('Utilities'),
                   ('Professional fees'), ('Marketing'), ('Software'), ('Other')) AS c (name);

CREATE TABLE expenses (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id  BIGINT NOT NULL,
    expense_date     DATE NOT NULL,

    -- RESTRICT: a category or vendor with expenses cannot be deleted (deactivate it instead).
    category_id      BIGINT NOT NULL,
    vendor_id        BIGINT,                 -- optional: a taxi ride has no vendor on file

    description      VARCHAR(200),

    -- Before tax. Tax is worked out by the backend from the rate and the vendor.
    amount           NUMERIC(15, 2) NOT NULL,
    gst_rate         NUMERIC(5, 2) NOT NULL DEFAULT 0,
    cgst_amount      NUMERIC(15, 2) NOT NULL DEFAULT 0,
    sgst_amount      NUMERIC(15, 2) NOT NULL DEFAULT 0,
    igst_amount      NUMERIC(15, 2) NOT NULL DEFAULT 0,
    total            NUMERIC(15, 2) NOT NULL,

    -- Same modes as payments received.
    mode             VARCHAR(15) NOT NULL,
    reference        VARCHAR(50),
    notes            VARCHAR(500),

    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_expenses_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_expenses_category_id
        FOREIGN KEY (category_id) REFERENCES expense_categories (id) ON DELETE RESTRICT,
    CONSTRAINT fk_expenses_vendor_id
        FOREIGN KEY (vendor_id) REFERENCES vendors (id) ON DELETE RESTRICT,

    CONSTRAINT ck_expenses_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_expenses_gst_rate_range CHECK (gst_rate BETWEEN 0 AND 100),
    CONSTRAINT ck_expenses_tax_not_negative
        CHECK (cgst_amount >= 0 AND sgst_amount >= 0 AND igst_amount >= 0),

    -- Same state: CGST + SGST in equal halves. Another state: IGST only.
    CONSTRAINT ck_expenses_cgst_sgst_or_igst
        CHECK ((cgst_amount = sgst_amount AND igst_amount = 0) OR (cgst_amount = 0 AND sgst_amount = 0)),

    CONSTRAINT ck_expenses_total_adds_up
        CHECK (total = amount + cgst_amount + sgst_amount + igst_amount),

    -- Only a GST-registered vendor can charge GST. Whether the vendor has a GSTIN lives in
    -- another table, which a CHECK cannot read, so the service checks that; this check
    -- covers the case it can see: no vendor at all means no GST.
    CONSTRAINT ck_expenses_no_gst_without_vendor
        CHECK (vendor_id IS NOT NULL OR (gst_rate = 0 AND cgst_amount + sgst_amount + igst_amount = 0)),

    CONSTRAINT ck_expenses_mode CHECK (mode IN ('CASH', 'BANK_TRANSFER', 'UPI', 'CHEQUE', 'CARD'))
);

-- The list: an organization's expenses, newest first.
CREATE INDEX ix_expenses_organization_id_expense_date ON expenses (organization_id, expense_date DESC);
-- Foreign keys PostgreSQL does not index on its own (needed by the RESTRICT checks and filters).
CREATE INDEX ix_expenses_category_id ON expenses (category_id);
CREATE INDEX ix_expenses_vendor_id ON expenses (vendor_id);
