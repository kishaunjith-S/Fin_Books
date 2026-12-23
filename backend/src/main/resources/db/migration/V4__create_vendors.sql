-- Suppliers an organization buys from (goods, rent, services).
-- Expenses and bills will reference vendors from Phase 6.

CREATE TABLE vendors (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- RESTRICT: an organization that still has vendors cannot be deleted.
    organization_id    BIGINT NOT NULL,

    display_name       VARCHAR(150) NOT NULL,
    company_name       VARCHAR(150),

    -- The person we deal with at the supplier.
    contact_person     VARCHAR(100),
    email              VARCHAR(254),
    phone              VARCHAR(20),
    gstin              VARCHAR(15),

    -- The vendor's GST state. Compared with the organization's state on purchases:
    -- same state -> CGST + SGST, different state -> IGST. Needed to claim input tax credit.
    state_code         VARCHAR(2) NOT NULL,

    -- A vendor has one address, so no "billing_" prefix.
    address_line1      VARCHAR(200),
    address_line2      VARCHAR(200),
    city               VARCHAR(100),
    postal_code        VARCHAR(6),

    -- How many days we have to pay this vendor after a bill.
    payment_terms_days SMALLINT NOT NULL DEFAULT 0,

    -- Deactivated vendors disappear from pickers but keep their history.
    active             BOOLEAN NOT NULL DEFAULT TRUE,

    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_vendors_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,

    -- Unique within one organization; two organizations may buy from the same supplier.
    CONSTRAINT uq_vendors_organization_id_gstin UNIQUE (organization_id, gstin),

    CONSTRAINT ck_vendors_display_name_not_blank CHECK (length(trim(display_name)) > 0),
    CONSTRAINT ck_vendors_gstin_format
        CHECK (gstin ~ '^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$'),
    CONSTRAINT ck_vendors_state_code_format CHECK (state_code ~ '^[0-9]{2}$'),
    CONSTRAINT ck_vendors_postal_code_format CHECK (postal_code ~ '^[0-9]{6}$'),
    CONSTRAINT ck_vendors_payment_terms_days_range CHECK (payment_terms_days BETWEEN 0 AND 365)
);

-- Display names are unique per organization, ignoring case ("Acme" = "ACME").
-- Constraints cannot contain lower(...), so this is a unique index on an expression,
-- created after the table exists.
CREATE UNIQUE INDEX uq_vendors_organization_id_display_name
    ON vendors (organization_id, lower(display_name));
