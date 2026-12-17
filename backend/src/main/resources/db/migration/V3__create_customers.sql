-- People and businesses an organization sells to.
-- First table that belongs to an organization: every query filters by organization_id.

CREATE TABLE customers (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- RESTRICT: an organization that still has customers cannot be deleted.
    -- Financial data must never disappear as a side effect.
    organization_id       BIGINT NOT NULL,

    customer_type         VARCHAR(10) NOT NULL,
    display_name          VARCHAR(150) NOT NULL,
    company_name          VARCHAR(150),
    email                 VARCHAR(254),
    phone                 VARCHAR(20),
    gstin                 VARCHAR(15),

    -- Place of supply (GST state code). Compared with the organization's state in
    -- Phase 5: same state -> CGST + SGST, different state -> IGST.
    state_code            VARCHAR(2) NOT NULL,

    -- Billing address, kept in this table while a customer has exactly one.
    -- Moves to a customer_addresses table when shipping addresses arrive.
    billing_address_line1 VARCHAR(200),
    billing_address_line2 VARCHAR(200),
    billing_city          VARCHAR(100),
    billing_postal_code   VARCHAR(6),

    -- "Net 30": invoice due date = invoice date + payment_terms_days.
    payment_terms_days    SMALLINT NOT NULL DEFAULT 0,

    -- Deactivated customers disappear from pickers but keep their history.
    active                BOOLEAN NOT NULL DEFAULT TRUE,

    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_customers_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,

    -- Unique within one organization; two organizations may share a customer.
    CONSTRAINT uq_customers_organization_id_gstin UNIQUE (organization_id, gstin),

    CONSTRAINT ck_customers_customer_type CHECK (customer_type IN ('BUSINESS', 'INDIVIDUAL')),
    CONSTRAINT ck_customers_display_name_not_blank CHECK (length(trim(display_name)) > 0),
    CONSTRAINT ck_customers_gstin_format
        CHECK (gstin ~ '^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$'),
    CONSTRAINT ck_customers_state_code_format CHECK (state_code ~ '^[0-9]{2}$'),
    CONSTRAINT ck_customers_billing_postal_code_format CHECK (billing_postal_code ~ '^[0-9]{6}$'),
    CONSTRAINT ck_customers_payment_terms_days_range CHECK (payment_terms_days BETWEEN 0 AND 365)
);

-- Display names are unique per organization, ignoring case ("Acme" = "ACME").
-- A constraint cannot contain lower(...), so this is a unique *index* on an expression.
-- It also serves "customers of organization X ordered by name".
CREATE UNIQUE INDEX uq_customers_organization_id_display_name
    ON customers (organization_id, lower(display_name));
