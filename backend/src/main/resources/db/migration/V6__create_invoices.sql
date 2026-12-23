-- Sales invoices and their lines.
--
-- An invoice copies the customer's and each item's details onto itself, so it keeps
-- showing what was billed even after the customer or item is edited.
-- Totals are stored, not recalculated on every read: an issued invoice is a legal
-- document and must never change by a paisa if the rounding code changes later.

CREATE TABLE invoices (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id        BIGINT NOT NULL,

    -- RESTRICT: a customer with invoices cannot be deleted (deactivate instead).
    customer_id            BIGINT NOT NULL,

    -- NULL while DRAFT. Given when the invoice is issued, so deleted drafts leave no
    -- gaps. GST rules: consecutive, unique, at most 16 characters.
    invoice_number         VARCHAR(16),

    -- OVERDUE is not a status: it is worked out from due_date and the balance.
    status                 VARCHAR(15) NOT NULL DEFAULT 'DRAFT',

    invoice_date           DATE NOT NULL,
    due_date               DATE NOT NULL,

    -- Customer details copied from the customer (refreshed on every draft save).
    customer_name          VARCHAR(150) NOT NULL,
    customer_gstin         VARCHAR(15),
    billing_address_line1  VARCHAR(200),
    billing_address_line2  VARCHAR(200),
    billing_city           VARCHAR(100),
    billing_postal_code    VARCHAR(6),

    -- GST state code. Same as the organization's state -> CGST + SGST, otherwise IGST.
    place_of_supply        VARCHAR(2) NOT NULL,

    -- Calculated by the backend from the lines; anything the client sends is ignored.
    subtotal               NUMERIC(15, 2) NOT NULL DEFAULT 0,
    cgst_amount            NUMERIC(15, 2) NOT NULL DEFAULT 0,
    sgst_amount            NUMERIC(15, 2) NOT NULL DEFAULT 0,
    igst_amount            NUMERIC(15, 2) NOT NULL DEFAULT 0,
    total                  NUMERIC(15, 2) NOT NULL DEFAULT 0,

    notes                  VARCHAR(1000),

    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_invoices_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_invoices_customer_id
        FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE RESTRICT,

    -- Two organizations may both have INV-000001. NULLs (drafts) never clash.
    CONSTRAINT uq_invoices_organization_id_invoice_number UNIQUE (organization_id, invoice_number),

    CONSTRAINT ck_invoices_status
        CHECK (status IN ('DRAFT', 'ISSUED', 'PARTIALLY_PAID', 'PAID', 'VOID')),
    -- A draft has no number; every other status has one.
    CONSTRAINT ck_invoices_number_matches_status
        CHECK ((status = 'DRAFT') = (invoice_number IS NULL)),
    CONSTRAINT ck_invoices_due_date_not_before_invoice_date CHECK (due_date >= invoice_date),
    CONSTRAINT ck_invoices_place_of_supply_format CHECK (place_of_supply ~ '^[0-9]{2}$'),
    CONSTRAINT ck_invoices_amounts_not_negative
        CHECK (subtotal >= 0 AND cgst_amount >= 0 AND sgst_amount >= 0 AND igst_amount >= 0),
    -- Either CGST + SGST (same state) or IGST (different state), never both.
    CONSTRAINT ck_invoices_cgst_sgst_or_igst
        CHECK (igst_amount = 0 OR (cgst_amount = 0 AND sgst_amount = 0)),
    CONSTRAINT ck_invoices_total_adds_up
        CHECK (total = subtotal + cgst_amount + sgst_amount + igst_amount)
);

-- The invoice list: one organization's invoices, newest first.
CREATE INDEX ix_invoices_organization_id_invoice_date ON invoices (organization_id, invoice_date DESC);

-- PostgreSQL does not index foreign key columns by itself. Without this index,
-- deleting a customer would scan every invoice to check none points at it.
CREATE INDEX ix_invoices_customer_id ON invoices (customer_id);


CREATE TABLE invoice_items (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- No organization_id: a line is only ever read through its invoice, which has one.
    -- CASCADE: deleting a draft invoice deletes its lines.
    invoice_id      BIGINT NOT NULL,
    line_number     SMALLINT NOT NULL,

    -- NULL for a one-off line typed on the invoice. RESTRICT: an invoiced item cannot
    -- be deleted.
    item_id         BIGINT,

    -- Item details copied at the time of invoicing.
    name            VARCHAR(150) NOT NULL,
    description     VARCHAR(500),
    hsn_sac_code    VARCHAR(8),
    unit            VARCHAR(20),

    quantity        NUMERIC(12, 3) NOT NULL,
    unit_price      NUMERIC(15, 2) NOT NULL,
    gst_rate        NUMERIC(5, 2) NOT NULL,

    -- quantity x unit_price, rounded to the paisa: the taxable value.
    amount          NUMERIC(15, 2) NOT NULL,
    cgst_amount     NUMERIC(15, 2) NOT NULL DEFAULT 0,
    sgst_amount     NUMERIC(15, 2) NOT NULL DEFAULT 0,
    igst_amount     NUMERIC(15, 2) NOT NULL DEFAULT 0,

    CONSTRAINT fk_invoice_items_invoice_id
        FOREIGN KEY (invoice_id) REFERENCES invoices (id) ON DELETE CASCADE,
    CONSTRAINT fk_invoice_items_item_id
        FOREIGN KEY (item_id) REFERENCES items (id) ON DELETE RESTRICT,

    -- DEFERRABLE INITIALLY DEFERRED: checked at COMMIT instead of after each statement.
    -- Saving a draft replaces its lines, and Hibernate inserts the new line 1 before it
    -- deletes the old line 1; a normal unique constraint would reject that moment.
    CONSTRAINT uq_invoice_items_invoice_id_line_number
        UNIQUE (invoice_id, line_number) DEFERRABLE INITIALLY DEFERRED,

    CONSTRAINT ck_invoice_items_line_number_positive CHECK (line_number > 0),
    CONSTRAINT ck_invoice_items_name_not_blank CHECK (length(trim(name)) > 0),
    CONSTRAINT ck_invoice_items_hsn_sac_code_format CHECK (hsn_sac_code ~ '^[0-9]{4}([0-9]{2}){0,2}$'),
    CONSTRAINT ck_invoice_items_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_invoice_items_unit_price_not_negative CHECK (unit_price >= 0),
    CONSTRAINT ck_invoice_items_gst_rate_range CHECK (gst_rate BETWEEN 0 AND 100),
    CONSTRAINT ck_invoice_items_amounts_not_negative
        CHECK (amount >= 0 AND cgst_amount >= 0 AND sgst_amount >= 0 AND igst_amount >= 0),
    CONSTRAINT ck_invoice_items_cgst_sgst_or_igst
        CHECK (igst_amount = 0 OR (cgst_amount = 0 AND sgst_amount = 0))
);

-- For the item foreign key: deleting an item checks no line points at it.
CREATE INDEX ix_invoice_items_item_id ON invoice_items (item_id);
