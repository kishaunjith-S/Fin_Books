-- The seller's name is copied onto each invoice, like its GSTIN and state (V8).
-- An invoice is a legal document: renaming the organization later must not change
-- the name printed on invoices already issued.

ALTER TABLE invoices ADD COLUMN organization_name VARCHAR(150);

-- Fill existing invoices from their organization before the column becomes required.
UPDATE invoices i
SET organization_name = o.name
FROM organizations o
WHERE o.id = i.organization_id;

ALTER TABLE invoices ALTER COLUMN organization_name SET NOT NULL;
