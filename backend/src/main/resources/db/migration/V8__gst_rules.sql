-- GST rules.
--
-- 1. The seller's GST details are copied onto each invoice (printed on it, and they decide
--    the tax). A business without a GSTIN is not GST-registered and may not charge GST.
-- 2. A GSTIN starts with its state code: "29..." belongs to state 29 (Karnataka).

-- 1. Seller details on invoices ------------------------------------------------------

ALTER TABLE invoices
    ADD COLUMN organization_gstin      VARCHAR(15),
    ADD COLUMN organization_state_code VARCHAR(2);

-- Fill existing invoices from their organization before the columns become required.
UPDATE invoices i
SET organization_gstin      = o.gstin,
    organization_state_code = o.state_code
FROM organizations o
WHERE o.id = i.organization_id;

ALTER TABLE invoices ALTER COLUMN organization_state_code SET NOT NULL;

ALTER TABLE invoices
    ADD CONSTRAINT ck_invoices_organization_state_code_format
        CHECK (organization_state_code ~ '^[0-9]{2}$');

-- No GSTIN on the invoice -> no GST on it.
ALTER TABLE invoices
    ADD CONSTRAINT ck_invoices_no_gst_without_gstin
        CHECK (organization_gstin IS NOT NULL
               OR (cgst_amount = 0 AND sgst_amount = 0 AND igst_amount = 0));

-- 2. GSTIN prefix = state code -------------------------------------------------------
-- left(gstin, 2) is the first two characters. A NULL GSTIN passes (the check is NULL).

ALTER TABLE organizations
    ADD CONSTRAINT ck_organizations_gstin_matches_state_code CHECK (left(gstin, 2) = state_code);

ALTER TABLE customers
    ADD CONSTRAINT ck_customers_gstin_matches_state_code CHECK (left(gstin, 2) = state_code);

ALTER TABLE vendors
    ADD CONSTRAINT ck_vendors_gstin_matches_state_code CHECK (left(gstin, 2) = state_code);

ALTER TABLE invoices
    ADD CONSTRAINT ck_invoices_organization_gstin_matches_state_code
        CHECK (left(organization_gstin, 2) = organization_state_code);
