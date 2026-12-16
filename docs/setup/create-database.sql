-- One-time local database setup for Fin_Books.
-- Run as the "postgres" superuser:
--   psql -U postgres -f docs/setup/create-database.sql
--
-- No password is stored in this file. The \password line at the end makes psql
-- ask you to type one for finbooks_app; put that same password in backend/.env.

-- The application's own login. It is NOT a superuser, so a bug or SQL injection
-- in the app cannot drop other databases or change server settings.
CREATE ROLE finbooks_app LOGIN;

-- The database, owned by the app user so Flyway can create tables in it.
CREATE DATABASE fin_books OWNER finbooks_app ENCODING 'UTF8';

\password finbooks_app
