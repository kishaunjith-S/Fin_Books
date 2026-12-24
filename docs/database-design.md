# Fin_Books Database Design

Last updated: 2026-12-24 (Phase 9b)

## 1. Current state

| Item | Value |
|---|---|
| Server | PostgreSQL 18, local Windows service, port 5432 |
| Database | `fin_books` (UTF8), owned by `finbooks_app` |
| App login | `finbooks_app` (not a superuser) |
| Tables | `organizations`, `customers`, `vendors`, `items`, `invoices`, `invoice_items`, `invoice_number_sequences`, `payments`, `payment_allocations`, `expense_categories`, `expenses`, `users`, `organization_members`, `refresh_tokens`, `organization_invitations`, `accounts`, `journal_entries`, `journal_lines`, `audit_events`, plus `flyway_schema_history` (Flyway's own) |
| Migrations | V1 to V15 in `backend/src/main/resources/db/migration/` (latest: `V15__manual_journals.sql`) |

Setup script: [setup/create-database.sql](setup/create-database.sql).

## 2. How the schema changes

- Every change is a Flyway migration in `backend/src/main/resources/db/migration/`.
- File names: `V<number>__<description>.sql`, for example `V1__create_organizations.sql`. Two underscores after the number.
- **Never edit a migration that has already run.** Flyway stores a checksum of each applied file and refuses to start if it changes. To fix something, add a new migration.
- Hibernate runs with `spring.jpa.hibernate.ddl-auto=validate`: it never creates or alters tables, it only checks that entities match them.

Why not let Hibernate generate tables: see [ADR 002](decisions/002-flyway-owns-schema.md).

## 3. Conventions

Confirmed with the `organizations` table: `BIGINT` identity keys, snake_case, `TIMESTAMPTZ` audit columns, named constraints. Codes such as state and currency use `VARCHAR` + a `CHECK` on the format instead of `CHAR(n)`: PostgreSQL recommends `VARCHAR`/`TEXT`, and Hibernate's schema validation maps Java `String` to `VARCHAR`.

Constraint names: `uq_<table>_<column>` (unique), `ck_<table>_<rule>` (check), `fk_<table>_<column>` (foreign key).

| Topic | Convention | Reason |
|---|---|---|
| Table names | plural, snake_case: `customers`, `invoice_items` | common PostgreSQL style |
| Column names | snake_case: `created_at`, `organization_id` | Hibernate maps `createdAt` → `created_at` by default |
| Primary keys | `id BIGINT GENERATED ALWAYS AS IDENTITY` | simple, fast, ordered; revisit if public IDs are needed |
| Foreign keys | `<table_singular>_id`, always with a real `FOREIGN KEY` constraint | the database rejects orphan rows |
| Tenant column | `organization_id BIGINT NOT NULL REFERENCES organizations(id)` on every business table | [ADR 003](decisions/003-organization-id-from-phase-3.md) |
| Per-organization uniqueness | composite unique keys, e.g. `UNIQUE (organization_id, invoice_number)` | two organizations may both have INV-0001 |
| Money | `NUMERIC(15,2)` ↔ Java `BigDecimal` | exact decimal; never `REAL`/`DOUBLE` |
| Tax rates | `NUMERIC(5,2)` (e.g. 18.00) | |
| Quantities | `NUMERIC(12,3)` | allows fractional units (kg, hours) |
| Timestamps | `TIMESTAMPTZ`, columns `created_at`, `updated_at` | stored in UTC, shown in local time by the frontend |
| Business dates | `DATE` (invoice date, due date) | a date, not a moment |
| Status values | `VARCHAR` + `CHECK` constraint, mapped to a Java enum | readable in SQL, safe to reorder the enum |
| Deleting records | prefer status changes (Void) or soft delete for financial records | accounting history must not disappear |

## 4. Tables

### organizations (V1)

The business using Fin_Books. Every business table will reference it.

| Column | Type | Rules | Notes |
|---|---|---|---|
| `id` | `BIGINT GENERATED ALWAYS AS IDENTITY` | primary key | |
| `name` | `VARCHAR(150)` | `NOT NULL`, not blank | shown on invoices |
| `gstin` | `VARCHAR(15)` | `UNIQUE`, GSTIN format check, nullable | NULL = not GST-registered |
| `state_code` | `VARCHAR(2)` | `NOT NULL`, two digits | GST state code; decides CGST+SGST vs IGST |
| `currency_code` | `VARCHAR(3)` | `NOT NULL DEFAULT 'INR'`, `^[A-Z]{3}$` | not editable after creation |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT now()` | |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT now()` | set by the entity on every profile update |

Seed (V2): `Demo Company`, state `29`, `INR`, id 1. Since Phase 7 nobody belongs to it by default; [setup/join-demo-company.sql](setup/join-demo-company.sql) (dev only) moves your own account into it.

No foreign keys or extra indexes yet: the primary key and the unique GSTIN constraint each create an index automatically.

### customers (V3)

People and businesses an organization sells to. First table owned by an organization.

| Column | Type | Rules | Notes |
|---|---|---|---|
| `id` | `BIGINT GENERATED ALWAYS AS IDENTITY` | primary key | |
| `organization_id` | `BIGINT` | `NOT NULL`, FK → `organizations(id)` `ON DELETE RESTRICT` | tenant; never taken from the request |
| `customer_type` | `VARCHAR(10)` | `NOT NULL`, `IN ('BUSINESS','INDIVIDUAL')` | Java enum stored by name |
| `display_name` | `VARCHAR(150)` | `NOT NULL`, not blank, unique per organization ignoring case | |
| `company_name` | `VARCHAR(150)` | nullable | |
| `email` | `VARCHAR(254)` | nullable | |
| `phone` | `VARCHAR(20)` | nullable | text, keeps `+` and leading zeros |
| `gstin` | `VARCHAR(15)` | nullable, GSTIN format, `UNIQUE (organization_id, gstin)` | |
| `state_code` | `VARCHAR(2)` | `NOT NULL`, two digits | place of supply for GST |
| `billing_address_line1` / `_line2` | `VARCHAR(200)` | nullable | |
| `billing_city` | `VARCHAR(100)` | nullable | |
| `billing_postal_code` | `VARCHAR(6)` | nullable, `^[0-9]{6}$` | PIN code |
| `payment_terms_days` | `SMALLINT` | `NOT NULL DEFAULT 0`, 0–365 | due date = invoice date + this |
| `active` | `BOOLEAN` | `NOT NULL DEFAULT TRUE` | deactivate instead of deleting |
| `created_at`, `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT now()` | set by `@PrePersist` / `@PreUpdate` |

Indexes:
- `uq_customers_organization_id_display_name` — unique index on `(organization_id, lower(display_name))`. An index, not a constraint, because constraints cannot contain expressions like `lower()`.
- `uq_customers_organization_id_gstin` — from the unique constraint.
- Both start with `organization_id`, so "this organization's customers" is served without a separate index on the foreign key.
- No trigram index for `ILIKE '%term%'` search yet: with hundreds of customers per organization a scan is fast. Add `pg_trgm` only if measurements show search is slow.

Design notes:
- The billing address lives in this table while there is exactly one per customer (a separate table would only add a join). It moves to `customer_addresses` when shipping addresses are added.
- Deleting a customer is allowed only while they have no transactions; from Phase 5 the foreign keys from invoices will block it (surfaced as 409).

### vendors (V4)

Suppliers an organization buys from. Same pattern as `customers`, with these differences:

| Difference | Why |
|---|---|
| No `customer_type` column (and no type check) | Vendors are not split into businesses and individuals |
| New `contact_person VARCHAR(100)` | The person the organization deals with at the supplier |
| Address columns `address_line1`, `address_line2`, `city`, `postal_code` (no `billing_` prefix) | A vendor has one address |
| `state_code` meaning | The vendor's GST state: same as the organization's → CGST + SGST on purchases, different → IGST; needed for input tax credit |
| `payment_terms_days` meaning | How many days the organization has to pay the vendor |

Constraints and indexes mirror `customers`: `fk_vendors_organization_id` (`ON DELETE RESTRICT`), `uq_vendors_organization_id_gstin`, unique index `uq_vendors_organization_id_display_name` on `(organization_id, lower(display_name))`, and `ck_vendors_*` format and range checks.

### items (V5)

Goods and services an organization sells; invoice lines pick from them.

| Column | Type | Rules | Notes |
|---|---|---|---|
| `id` | `BIGINT GENERATED ALWAYS AS IDENTITY` | primary key | |
| `organization_id` | `BIGINT` | `NOT NULL`, FK → `organizations(id)` `ON DELETE RESTRICT` | tenant; never taken from the request |
| `item_type` | `VARCHAR(10)` | `NOT NULL`, `IN ('GOODS','SERVICE')` | Java enum `ItemType` stored by name |
| `name` | `VARCHAR(150)` | `NOT NULL`, not blank, unique per organization ignoring case | shown on invoice lines |
| `sku` | `VARCHAR(50)` | nullable, not blank, unique per organization ignoring case | the organization's own code |
| `description` | `VARCHAR(500)` | nullable | default text for the invoice line |
| `unit` | `VARCHAR(20)` | nullable | free text: pcs, kg, hrs |
| `hsn_sac_code` | `VARCHAR(8)` | nullable, 4, 6 or 8 digits | HSN for goods, SAC for services |
| `selling_price` | `NUMERIC(15,2)` | `NOT NULL DEFAULT 0`, `>= 0` | before GST; Java `BigDecimal` |
| `gst_rate` | `NUMERIC(5,2)` | `NOT NULL DEFAULT 0`, 0–100 | percent: 18.00 = 18% |
| `active` | `BOOLEAN` | `NOT NULL DEFAULT TRUE` | deactivate instead of deleting |
| `created_at`, `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT now()` | set by `@PrePersist` / `@PreUpdate` |

Indexes: unique `uq_items_organization_id_name` on `(organization_id, lower(name))` and `uq_items_organization_id_sku` on `(organization_id, lower(sku))`. Many items may have no SKU, because NULLs never count as duplicates.

Design notes:
- **Invoices copy item details.** An invoice line will store its own name, HSN/SAC, price and GST rate as they were on the invoice date, so editing an item never changes an issued invoice.
- **`ck_items_hsn_sac_code_matches_type`:** `(item_type = 'SERVICE') = (hsn_sac_code LIKE '99%')`. SAC codes start with 99 (HSN chapter 99 is services); goods codes never do. The service checks the same rule first to give a clear 400 message.
- **GST rate range, not a fixed list.** Rate slabs change by government notification (the September 2025 reform moved most items to 5% or 18%, plus 40%). The frontend offers the common rates; the database only checks 0–100, so a rate change needs no migration.
- Deleting is allowed while an item is unused; invoice lines will block it with a foreign key (409) from the invoices migration onwards.
- Left out on purpose: stock tracking, purchase price (Phase 6), tax-inclusive prices, price lists.

### invoices and invoice_items (V6)

Sales invoices and their lines. The Java entity for a line is `InvoiceLine`, so it is not confused with `Item`.

Life cycle: `DRAFT` (editable, deletable, no number) → `ISSUED` (numbered, locked) → `PARTIALLY_PAID` / `PAID` (Phase 6); an issued invoice can be `VOID`ed and keeps its number. "Overdue" is not stored: it is due date passed + money still owed, worked out when needed.

**invoices**

| Column | Type | Rules | Notes |
|---|---|---|---|
| `id`, `organization_id` | | as every table | |
| `customer_id` | `BIGINT` | `NOT NULL`, FK → `customers` `RESTRICT` | blocks deleting an invoiced customer (409) |
| `invoice_number` | `VARCHAR(16)` | NULL exactly when `DRAFT`; unique per organization | GST: consecutive, ≤ 16 characters; given on issue |
| `status` | `VARCHAR(15)` | `DRAFT`, `ISSUED`, `PARTIALLY_PAID`, `PAID`, `VOID` | Java enum `InvoiceStatus` |
| `invoice_date`, `due_date` | `DATE` | `due_date >= invoice_date` | due date defaults to invoice date + customer's terms |
| `customer_name`, `customer_gstin`, `billing_*` | text | | copied from the customer on every draft save |
| `place_of_supply` | `VARCHAR(2)` | two digits | defaults to the customer's state |
| `subtotal`, `cgst_amount`, `sgst_amount`, `igst_amount`, `total` | `NUMERIC(15,2)` | ≥ 0; never CGST/SGST and IGST together; `total` = the sum | calculated by the backend only |
| `notes` | `VARCHAR(1000)` | | |

**invoice_items**

| Column | Type | Rules | Notes |
|---|---|---|---|
| `invoice_id` | `BIGINT` | FK → `invoices` `ON DELETE CASCADE` | no `organization_id`: always read through its invoice |
| `line_number` | `SMALLINT` | > 0; unique per invoice, `DEFERRABLE INITIALLY DEFERRED` | |
| `item_id` | `BIGINT` | nullable, FK → `items` `RESTRICT` | NULL = one-off line |
| `name`, `description`, `hsn_sac_code`, `unit` | text | name not blank | copied from the item; typed values override |
| `quantity` | `NUMERIC(12,3)` | > 0 | |
| `unit_price`, `gst_rate` | `NUMERIC(15,2)`, `NUMERIC(5,2)` | ≥ 0, rate 0–100 | |
| `amount`, `cgst_amount`, `sgst_amount`, `igst_amount` | `NUMERIC(15,2)` | ≥ 0; CGST/SGST or IGST | per-line GST, rounded `HALF_UP` to the paisa |

Indexes: `ix_invoices_organization_id_invoice_date` (the list, newest first); `ix_invoices_customer_id` and `ix_invoice_items_item_id`, because PostgreSQL does not index foreign key columns itself and deleting a customer or item would otherwise scan every invoice.

Design notes:
- **Totals are stored**, so an issued invoice never changes if the rounding code changes. Two checks keep them honest: `total = subtotal + cgst + sgst + igst`, and CGST/SGST and IGST are never both non-zero.
- **GST is per line, rounded per half.** Same state: CGST = SGST = amount × rate/2 %, each rounded; different state: IGST = amount × rate %. So 5% of ₹0.10 is ₹0.01 as IGST but ₹0.00 + ₹0.00 as CGST + SGST — the same as other GST software.
- **Deferred unique line numbers:** saving a draft replaces its lines, and Hibernate inserts the new lines before deleting the old ones. The constraint is checked at commit, when the old rows are gone.

### invoice_number_sequences (V7) and invoice status timestamps

One counter row per organization: `organization_id` (primary key, FK → `organizations`), `prefix` (`VARCHAR(10)`, default `'INV-'`), `next_number` (`BIGINT`, default 1, > 0). The row is created on the organization's first issue with `INSERT … ON CONFLICT DO NOTHING`. Numbers look like `INV-000001` (10 characters; GST allows 16).

V7 also adds `invoices.issued_at` (set exactly when the status is not `DRAFT`) and `invoices.voided_at` (set exactly when the status is `VOID`), each with a check constraint.

How issuing stays consecutive with no duplicates and no gaps:
1. Lock the invoice row (`SELECT … FOR UPDATE`) and check it is a draft. Without this lock, two clicks on one draft both see `DRAFT`, both take a number, and the first number is lost.
2. Lock the organization's counter row, take `next_number`, add one.
3. Save the invoice with the number; commit releases both locks.

A second issue in the same organization waits at step 2 and then reads the updated counter. A failure anywhere rolls the counter back with everything else. Locks are always taken in the same order (invoice, then counter), so two requests cannot deadlock. A PostgreSQL `SEQUENCE` was rejected because it never takes back a number from a failed transaction, which would leave gaps.

`InvoiceIssueConcurrencyTest` proves both locks: removing the counter lock makes concurrent issues collide on the unique number; removing the invoice lock makes a double-issued draft skip `INV-000001`.

### GST rules (V8)

- **Seller details on invoices:** `invoices.organization_gstin` (nullable) and `organization_state_code` (`NOT NULL`) are copied from the organization on every draft save and frozen on issue. They decide the tax: no GSTIN → the business is not GST-registered → every line is charged 0% (the line's `gst_rate` is stored as 0, the rate actually charged); otherwise place of supply = `organization_state_code` → CGST + SGST, else IGST. `ck_invoices_no_gst_without_gstin` rejects any tax amount on an invoice without a seller GSTIN. Issuing refuses (409) a draft whose seller details differ from the organization's current ones, so issuing never changes totals silently.
- **GSTIN prefix = state code:** `ck_organizations_gstin_matches_state_code`, `ck_customers_…`, `ck_vendors_…` and `ck_invoices_organization_gstin_matches_state_code`, all `left(gstin, 2) = state_code` (a NULL GSTIN passes). The API checks it first with the class-level `@GstinMatchesState` annotation, which reports the error on the `gstin` field.
- Existing invoices were filled from their organization by the migration. Demo Company was given the sample GSTIN `29AAAAA0000A1Z5` before V8, so its two invoices (made before this rule) stay valid.
- Left out: GSTIN checksum, HSN required on lines, composition scheme, reverse charge, exports/SEZ, e-invoicing (IRN), cess.

### Seller name (V9)

- `invoices.organization_name VARCHAR(150) NOT NULL`, copied from the organization on every draft save and again on issue (the name decides no figures, so a rename needs no new save). An issued invoice keeps the name it was issued under, even if the organization is renamed later. The migration filled existing invoices from their organization before adding `NOT NULL`.

### payments and payment_allocations (V10)

A payment is money received from one customer, split across one or more of their invoices.

**payments**

| Column | Type | Notes |
|---|---|---|
| `id` | `BIGINT` identity | |
| `organization_id` | `BIGINT NOT NULL` | FK → organizations, `ON DELETE RESTRICT` |
| `customer_id` | `BIGINT NOT NULL` | FK → customers, `ON DELETE RESTRICT` (a customer with payments cannot be deleted) |
| `payment_date` | `DATE NOT NULL` | not in the future (checked by the service) |
| `amount` | `NUMERIC(15,2) NOT NULL` | `ck_payments_amount_positive` |
| `mode` | `VARCHAR(15) NOT NULL` | `ck_payments_mode`: CASH, BANK_TRANSFER, UPI, CHEQUE, CARD |
| `reference` | `VARCHAR(50)` | UTR or cheque number |
| `notes` | `VARCHAR(500)` | |
| `created_at` | `TIMESTAMPTZ NOT NULL` | |

Index `ix_payments_organization_id_payment_date` (date descending, the list's order) and `ix_payments_customer_id`.

**payment_allocations**: how much of a payment went to each invoice.

| Column | Type | Notes |
|---|---|---|
| `id` | `BIGINT` identity | |
| `payment_id` | `BIGINT NOT NULL` | FK → payments, `ON DELETE CASCADE` (the split goes with its payment) |
| `invoice_id` | `BIGINT NOT NULL` | FK → invoices, `ON DELETE RESTRICT` |
| `amount` | `NUMERIC(15,2) NOT NULL` | `ck_payment_allocations_amount_positive` |

`uq_payment_allocations_payment_id_invoice_id`: one share per invoice per payment. Index `ix_payment_allocations_invoice_id` (an invoice's payments).

**invoices.amount_paid** `NUMERIC(15,2) NOT NULL DEFAULT 0`: the sum of the invoice's shares, kept by the service (stored, so balances and statuses need no adding up on every list). Checks:
- `ck_invoices_amount_paid_range`: 0 ≤ amount_paid ≤ total (no overpaying).
- `ck_invoices_status_matches_amount_paid`: DRAFT, ISSUED and VOID have nothing paid; PARTIALLY_PAID is strictly between 0 and the total; PAID is exactly the total. So a void invoice can never keep money, and the status can never disagree with the money.

Rules kept by the service: the shares add up exactly to the payment; only the payment's customer's ISSUED or PARTIALLY_PAID invoices; invoices are locked (`SELECT … FOR UPDATE`, in id order so two payments never wait on each other) before their balance is read. Payments are not edited: deleting one takes every share back off its invoice.

Left out: advance payments / customer credit, TDS, refunds, receipts as PDF, bank reconciliation.

### expense_categories and expenses (V11)

An expense is money already spent and paid (nothing is owed afterwards; vendor bills are left for later).

**expense_categories**: `id`, `organization_id` (FK, RESTRICT), `name VARCHAR(60)` (not blank), `active`, `created_at`. `uq_expense_categories_organization_id_name` on `(organization_id, lower(name))`. V11 gave every existing organization Rent, Salaries, Travel, Office supplies, Utilities, Professional fees, Marketing, Software and Other. In Phase 9 each category becomes an expense account.

**expenses**

| Column | Type | Notes |
|---|---|---|
| `id` | `BIGINT` identity | |
| `organization_id` | `BIGINT NOT NULL` | FK → organizations, RESTRICT |
| `expense_date` | `DATE NOT NULL` | not in the future (service) |
| `category_id` | `BIGINT NOT NULL` | FK → expense_categories, RESTRICT (a used category can only be deactivated) |
| `vendor_id` | `BIGINT` | optional; FK → vendors, RESTRICT |
| `description` | `VARCHAR(200)` | |
| `amount` | `NUMERIC(15,2) NOT NULL` | before tax, `> 0` |
| `gst_rate` | `NUMERIC(5,2) NOT NULL` | the rate actually charged (0 without a GST-registered vendor) |
| `cgst_amount`, `sgst_amount`, `igst_amount` | `NUMERIC(15,2) NOT NULL` | worked out by `GstCalculator`, as on invoice lines |
| `total` | `NUMERIC(15,2) NOT NULL` | amount + tax |
| `mode` | `VARCHAR(15) NOT NULL` | same five modes as payments |
| `reference`, `notes` | `VARCHAR(50)`, `VARCHAR(500)` | |
| `created_at`, `updated_at` | `TIMESTAMPTZ NOT NULL` | expenses can be edited |

Checks: `ck_expenses_amount_positive`, `ck_expenses_gst_rate_range`, `ck_expenses_tax_not_negative`, `ck_expenses_cgst_sgst_or_igst` (equal CGST and SGST with no IGST, or IGST only), `ck_expenses_total_adds_up`, `ck_expenses_no_gst_without_vendor`, `ck_expenses_mode`. Indexes: `(organization_id, expense_date DESC)` for the list, `category_id`, `vendor_id`.

GST rule (service): only a vendor with a GSTIN charges GST. Vendor in the organization's state → CGST + SGST, otherwise IGST. Whether the vendor has a GSTIN is in another table, which a CHECK cannot read, so the database can only enforce "no vendor, no GST".

Left out: vendor bills, receipt uploads, expenses billed on to customers, recurring expenses, tax-inclusive amounts, input tax credit report (Phase 8).

### users, organization_members and refresh_tokens (V12)

`users`: a person who can log in, not tied to one organization. Plural because `USER` is reserved in PostgreSQL.

| Column | Type | Notes |
|---|---|---|
| id | BIGINT identity | PK |
| email | VARCHAR(254) | unique; stored trimmed and lower case (`ck_users_email_normalized`) |
| password_hash | VARCHAR(100) | `{bcrypt}$2a$10$...`, never the password |
| full_name | VARCHAR(100) | not blank |
| active | BOOLEAN | inactive users cannot log in or refresh |
| failed_login_count | SMALLINT | wrong passwords in a row; 5 → `locked_until` = now + 15 min |
| locked_until | TIMESTAMPTZ | null = not locked |
| last_login_at, created_at, updated_at | TIMESTAMPTZ | |

`organization_members`: (organization_id, user_id) unique, `role` in ADMIN / ACCOUNTANT / VIEWER. Organization FK RESTRICT (an organization with members is not deleted by accident), user FK CASCADE. Index on `user_id` for login.

`refresh_tokens`: `user_id` (CASCADE), `organization_id` (CASCADE), `token_hash` CHAR(64) unique (SHA-256 hex, checked by `ck_refresh_tokens_token_hash_format`), `created_at`, `expires_at` (after `created_at`), `revoked_at`. Indexes on `user_id` (revoke all of a user's sessions) and `organization_id`. `NightlyCleanup` deletes rows 30 days after they expired (Phase 10b).

### organization_invitations (V13)

| Column | Type | Notes |
|---|---|---|
| id | BIGINT identity | PK |
| organization_id | BIGINT | FK CASCADE |
| email | VARCHAR(254) | trimmed, lower case (checked) |
| role | VARCHAR(15) | ADMIN / ACCOUNTANT / VIEWER |
| token_hash | CHAR(64) | SHA-256 hex of the link's token, unique; replaced by "New link" |
| invited_by | BIGINT | FK users, SET NULL |
| created_at, expires_at | TIMESTAMPTZ | 7 days |
| accepted_at, cancelled_at | TIMESTAMPTZ | at most one is set (`ck_organization_invitations_accepted_or_cancelled`) |

Partial unique index `uq_organization_invitations_open_email` on (organization_id, email) `WHERE accepted_at IS NULL AND cancelled_at IS NULL`: one open invitation per email, while used or cancelled ones do not block a new one.

### accounts, journal_entries and journal_lines (V14)

The double-entry ledger ([ADR 011](decisions/011-double-entry-ledger.md)).

**accounts**

| Column | Type | Notes |
|---|---|---|
| id | BIGINT identity | PK; also UNIQUE (id, organization_id) for the lines' composite FK |
| organization_id | BIGINT | FK RESTRICT |
| code | VARCHAR(10) | 3-10 digits, unique per organization |
| name | VARCHAR(100) | not blank |
| type | VARCHAR(10) | ASSET / LIABILITY / EQUITY / INCOME / EXPENSE |
| system_key | VARCHAR(20) | CASH, BANK, RECEIVABLE, INPUT_/OUTPUT_ CGST/SGST/IGST, OWNER_CAPITAL, SALES; unique per organization; NULL for other accounts |
| expense_category_id | BIGINT | FK RESTRICT, unique: the category's expense account (must be EXPENSE and not a system account) |
| active | BOOLEAN | |
| created_at | TIMESTAMPTZ | |

**journal_entries**

| Column | Type | Notes |
|---|---|---|
| id | BIGINT identity | PK; also UNIQUE (id, organization_id) |
| organization_id | BIGINT | FK RESTRICT |
| entry_date | DATE | a reversal has the date of the entry it reverses |
| kind | VARCHAR(20) | INVOICE_ISSUED / INVOICE_VOIDED / PAYMENT_RECEIVED / PAYMENT_DELETED / EXPENSE_RECORDED / EXPENSE_REVERSED / MANUAL |
| source_id | BIGINT | the invoice, payment or expense; no FK (deleted records keep their history); NULL exactly for MANUAL |
| description | VARCHAR(200) | |
| reverses_entry_id | BIGINT | FK to journal_entries; set exactly on the three reversal kinds; unique (an entry is reversed at most once) |
| created_at | TIMESTAMPTZ | when it was posted |

Indexes: (organization_id, entry_date) for reports; (organization_id, kind, source_id) to find a record's entry.

**journal_lines**

| Column | Type | Notes |
|---|---|---|
| id | BIGINT identity | PK |
| journal_entry_id, organization_id | BIGINT | composite FK to journal_entries (id, organization_id) |
| line_number | SMALLINT | > 0, unique per entry |
| account_id | BIGINT | composite FK (account_id, organization_id) to accounts: a line cannot use another organization's account |
| debit, credit | NUMERIC(15,2) | exactly one of them above zero, the other zero |

Indexes: account_id; (organization_id, account_id) INCLUDE (journal_entry_id, debit, credit) since V17, so an organization's balances read only its own lines, from the index alone.

**Guards (triggers):**
- `tr_journal_entries_balance`, `tr_journal_lines_balance`: deferred constraint triggers; at commit, every entry needs at least two lines and equal debits and credits.
- `tr_journal_entries_immutable`, `tr_journal_lines_immutable`: refuse UPDATE and DELETE.
- `purge_organization_ledger(org)`: the one way to delete a ledger (for removing a whole organization); it allows the deletes for the rest of its own transaction only.

V14 also created every existing organization's accounts and posted its issued (and voided) invoices, payments and expenses with the same rules as the Java code.

### Manual journals (V15)

[ADR 012](decisions/012-manual-journals-and-ledger-reports.md). Constraint changes only; no journal row is touched.

- `ck_journal_entries_kind`: adds `MANUAL_REVERSED`, the reversal of a manual journal.
- `ck_journal_entries_source`: `MANUAL` and `MANUAL_REVERSED` entries, and only they, have no `source_id`.
- `ck_journal_entries_reversal_kinds`: `MANUAL_REVERSED` is a reversal kind, so it must point at the entry it reverses.
- `ck_accounts_app_accounts_active`: system accounts and expense-category accounts are always active, since the app posts to them by itself. Accounts people add (no `system_key`, no `expense_category_id`) can be deactivated.
- `ix_journal_entries_manual`: partial index on `(organization_id, entry_date DESC, id DESC)` for manual journals, for the newest-first list.

### audit_events (V16)

One row per change that matters (ADR 014), written by the app in the same transaction as the change.

| Column | Type | Notes |
|---|---|---|
| organization_id | BIGINT | CASCADE: the log goes with its organization |
| user_id | BIGINT, null | who; SET NULL if that user is ever deleted |
| action | VARCHAR(40) | `AuditAction` name, e.g. `INVOICE_ISSUED` (`ck_audit_events_action`: capitals and underscores) |
| entity_type, entity_id | VARCHAR(20), BIGINT null | the record it happened to (`AuditEntity`); the id stays after a deletion |
| summary | VARCHAR(300) | the sentence a person reads, written at the time; not blank |
| created_at | TIMESTAMPTZ | |

Trigger `trg_audit_events_append_only` refuses every `UPDATE`. Index `ix_audit_events_organization_created` on (organization_id, created_at DESC, id DESC) for the activity page.

Invitations are deleted by `NightlyCleanup` 30 days after they expired.

### Ledger index by organization (V17)

[ADR 017](decisions/017-performance-ledger-paging-indexes-smaller-image.md). `ix_journal_lines_organization_account (organization_id, account_id) INCLUDE (journal_entry_id, debit, credit)`. Measured at 56,740 lines: a small organization's balances went from a sequential scan of every organization's lines (28 ms) to an index-only scan of its own 281 (2.6 ms). No table changes.

## 5. Planned tables by phase

| Phase | Tables |
|---|---|
| 3 | `organizations` ✅, `customers` ✅, `vendors` ✅ |
| 5 | `items` ✅, `invoices` ✅, `invoice_items` ✅, `invoice_number_sequences` ✅ |
| 6 | `payments` ✅, `payment_allocations` ✅, `expenses` ✅, `expense_categories` ✅ |
| 7 | `users` ✅, `organization_members` ✅, `refresh_tokens` ✅, `organization_invitations` ✅ |
| 9 | `accounts` ✅, `journal_entries` ✅, `journal_lines` ✅ |

Each table will be designed here (columns, keys, constraints, indexes, cascade rules) before its entity is written.
