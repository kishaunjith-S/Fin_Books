-- Until login exists (Phase 7), the whole app works with this one organization.
-- It gets id 1 because it is the first row in an empty identity column;
-- application.properties points finbooks.default-organization-id at it.

INSERT INTO organizations (name, state_code, currency_code)
VALUES ('Demo Company', '29', 'INR');
