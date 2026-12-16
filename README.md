# Fin_Books

A full-stack accounting and financial management app inspired by Zoho Books, built to learn Spring Boot and React properly: invoicing with GST, payments, expenses, reports and, later, double-entry bookkeeping.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2, Maven |
| Database | PostgreSQL 18, Spring Data JPA (Hibernate), Flyway |
| Frontend | React, Vite, Tailwind CSS (planned) |

The backend is a **modular monolith**: one deployable application, split into feature modules (`customer`, `invoice`, `payment`, ...) under `com.finbooks`.

## Repository layout

```
Fin_Books/
├── backend/     Spring Boot API (com.finbooks)
├── frontend/    React app (coming soon)
└── docs/        Architecture, database design and progress notes (coming soon)
```

## Running the backend

Requirements: Java 21 and PostgreSQL 18. Maven is downloaded by the included wrapper.

### One-time database setup

1. Create the app's database user and database (asks for the `postgres` password, then a new password for `finbooks_app`):

   ```powershell
   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres -f docs\setup\create-database.sql
   ```

2. Save that `finbooks_app` password in `backend\.env` (Git ignores this file):

   ```powershell
   powershell -ExecutionPolicy Bypass -File docs\setup\set-db-password.ps1
   ```

   `backend\.env.example` lists every setting the app reads.

### Start it

Run Maven commands from inside `backend\`:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Then check it is up:

```powershell
curl.exe http://localhost:8080/api/health
```

Expected response:

```json
{"status":"UP","application":"fin-books","timestamp":"..."}
```

Run the tests:

```powershell
cd backend
.\mvnw.cmd test
```

## Status

Phase 1 (Foundation): backend scaffolded with a health-check endpoint and connected to PostgreSQL through Flyway. The React app is next.
