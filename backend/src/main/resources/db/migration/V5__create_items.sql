-- Goods and services an organization sells. Invoice lines will pick an item and
-- copy its name, HSN/SAC code, price and GST rate at the time of invoicing (Phase 5),
-- so editing an item later never changes an invoice already issued.

CREATE TABLE items (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- RESTRICT: an organization that still has items cannot be deleted.
    organization_id  BIGINT NOT NULL,

    -- 'GOODS' or 'SERVICE' (Java enum ItemType, stored by name).
    item_type        VARCHAR(10) NOT NULL,

    name             VARCHAR(150) NOT NULL,

    -- The organization's own product code, optional.
    sku              VARCHAR(50),

    -- Default text for the invoice line; can be changed on each invoice.
    description      VARCHAR(500),

    -- Free text such as 'pcs', 'kg', 'hrs'.
    unit             VARCHAR(20),

    -- HSN (goods) or SAC (services) code for GST. HSN codes are 4, 6 or 8 digits;
    -- SAC codes are 6 digits and always start with 99 (HSN chapter 99 = services).
    hsn_sac_code     VARCHAR(8),

    -- Price before tax. NUMERIC is exact decimal: 0.1 + 0.2 is exactly 0.3.
    selling_price    NUMERIC(15, 2) NOT NULL DEFAULT 0,

    -- Percentage: 18.00 means 18%. Only the range is checked here, because the
    -- government changes the rate slabs (as in the 2025 reform); the form offers
    -- the common rates.
    gst_rate         NUMERIC(5, 2) NOT NULL DEFAULT 0,

    -- Deactivated items disappear from invoice pickers but keep their history.
    active           BOOLEAN NOT NULL DEFAULT TRUE,

    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_items_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,

    CONSTRAINT ck_items_item_type CHECK (item_type IN ('GOODS', 'SERVICE')),
    CONSTRAINT ck_items_name_not_blank CHECK (length(trim(name)) > 0),
    CONSTRAINT ck_items_sku_not_blank CHECK (length(trim(sku)) > 0),
    CONSTRAINT ck_items_hsn_sac_code_format CHECK (hsn_sac_code ~ '^[0-9]{4}([0-9]{2}){0,2}$'),

    -- A code starting with 99 is a service code (SAC); any other code is a goods code (HSN).
    -- So: SERVICE <=> code starts with 99. NULL codes pass (a CHECK that is NULL passes).
    CONSTRAINT ck_items_hsn_sac_code_matches_type
        CHECK ((item_type = 'SERVICE') = (hsn_sac_code LIKE '99%')),

    CONSTRAINT ck_items_selling_price_not_negative CHECK (selling_price >= 0),
    CONSTRAINT ck_items_gst_rate_range CHECK (gst_rate BETWEEN 0 AND 100)
);

-- Names and SKUs are unique per organization, ignoring case ("Pen" = "PEN").
-- Expressions such as lower(...) need a unique index rather than a constraint.
CREATE UNIQUE INDEX uq_items_organization_id_name
    ON items (organization_id, lower(name));

-- Several items may have no SKU: NULLs are never equal to each other in a unique index.
CREATE UNIQUE INDEX uq_items_organization_id_sku
    ON items (organization_id, lower(sku));
