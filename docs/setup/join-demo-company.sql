-- DEV ONLY. Makes your own account an ADMIN of "Demo Company" (organization 1), the one
-- holding all the sample customers, invoices and payments from earlier phases.
--
-- Why: sign-up always creates a NEW, empty organization. This script moves your account into
-- Demo Company instead, so you see the sample data after logging in.
--
-- 1. Sign up in the app with your own email and password.
-- 2. Put your email below (two places), then run this in psql or pgAdmin:
--      psql -U finbooks_app -d fin_books -f docs/setup/join-demo-company.sql
-- 3. Log out and log in again.
--
-- Never run this against a real (production) database.

BEGIN;

-- Your membership in Demo Company.
INSERT INTO organization_members (organization_id, user_id, role)
SELECT 1, id, 'ADMIN' FROM users WHERE email = lower('you@example.com')
ON CONFLICT (organization_id, user_id) DO NOTHING;

-- Login picks the oldest membership; drop the empty organization's membership so Demo
-- Company is the one you land in. (The empty organization itself stays; it is harmless.)
DELETE FROM organization_members
WHERE user_id = (SELECT id FROM users WHERE email = lower('you@example.com'))
  AND organization_id <> 1;

COMMIT;
