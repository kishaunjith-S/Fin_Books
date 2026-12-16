-- The business using Fin_Books. Every customer, invoice, payment and expense
-- will belong to exactly one organization (see docs/decisions/003).

CREATE TABLE organizations (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          VARCHAR(150) NOT NULL,

    -- GST Identification Number. Optional: small businesses may not be registered.
    -- Format: 2-digit state code + 10-character PAN + entity number + 'Z' + check character.
    gstin         VARCHAR(15),

    -- Official GST state code, e.g. '29' = Karnataka, '33' = Tamil Nadu.
    -- Decides CGST+SGST (same state) vs IGST (different state) in Phase 5.
    state_code    VARCHAR(2) NOT NULL,

    -- ISO 4217 currency code. Every amount in this organization uses it.
    currency_code VARCHAR(3) NOT NULL DEFAULT 'INR',

    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_organizations_gstin UNIQUE (gstin),
    CONSTRAINT ck_organizations_name_not_blank CHECK (length(trim(name)) > 0),
    CONSTRAINT ck_organizations_gstin_format
        CHECK (gstin ~ '^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$'),
    CONSTRAINT ck_organizations_state_code_format CHECK (state_code ~ '^[0-9]{2}$'),
    CONSTRAINT ck_organizations_currency_code_format CHECK (currency_code ~ '^[A-Z]{3}$')
);
