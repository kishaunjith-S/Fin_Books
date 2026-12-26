<div align="center">

# Fin_Books

**GST-ready accounting for Indian small businesses: invoices, payments, expenses and real double-entry books, in one place.**

[![CI](https://github.com/kishaunjith-S/Fin_Books/actions/workflows/ci.yml/badge.svg)](https://github.com/kishaunjith-S/Fin_Books/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-007396)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F)
![React 19](https://img.shields.io/badge/React-19-61DAFB)
![PostgreSQL 18](https://img.shields.io/badge/PostgreSQL-18-336791)

### [Try the live demo →](https://fin-books.onrender.com)

<sub>Hosted on a free plan: if nobody has visited for 15 minutes, the first page takes about 2 minutes to wake up. After that it is instant.</sub>

</div>

<p align="center">
  <img src="docs/images/dashboard.png" alt="The Fin_Books dashboard: receivables, overdue invoices, this month's sales and expenses, profit for the financial year and a 12-month chart" width="900">
</p>

---

## Why Fin_Books

Small businesses in India need three things from their accounts: invoices that get GST right, an honest picture of who owes what, and books an accountant can trust. Fin_Books does all three without spreadsheets.

- **GST done for you.** Pick the customer and the items; Fin_Books works out CGST and SGST, or IGST, from the place of supply, and checks each GSTIN against its state.
- **Books that always balance.** Every invoice, payment and expense posts a double-entry journal automatically. The trial balance, profit and loss and balance sheet come straight from the ledger.
- **Built for a team.** Invite your accountant and partners, give each a role, and see who changed what.
- **Your data stays yours.** Each organization's records are walled off on the server, on every request.

## Features

### 💼 Sales and invoicing
- Customers and items with GST details, search and filters
- Draft invoices with live totals; issue with gap-free numbers (`INV-000001`, `INV-000002`, ...); void instead of delete, so nothing disappears
- Print-ready **PDF invoices** with the amount in words and Indian ₹ grouping (₹1,25,000.00)

### 💸 Payments and expenses
- Record a payment once and **split it across several invoices**; balances and statuses update themselves
- Expenses by category, with GST worked out only when the vendor is GST-registered
- Vendor records alongside customers

### 📒 Accounting
- **Double-entry ledger** posted automatically by invoices, payments and expenses
- Manual journals for opening balances, owner's capital and loans, with one-click reversal
- A chart of accounts you can extend, and a ledger for every account
- **Trial balance, profit and loss and balance sheet** read from the ledger

### 🎨 Make it yours
- **Light and dark mode**, or follow your device
- Six accent colours, a compact layout for long lists, and a dark or light sidebar that folds away to icons
- Quick-create menu for invoices, payments, customers, items, expenses and journals from any page

### 📊 Dashboard and reports
- A dashboard with receivables, overdue invoices, this month's sales, money in and expenses, profit for the financial year and a 12-month chart
- Reports: profit and loss, receivables aging, sales by customer, sales by item and GST summary, each for any period and exportable to **CSV**

### 👥 Teams and security
- Sign up in seconds: your organization is created with you as its admin
- **Invite people by link** as admin, accountant or viewer; switch between organizations
- Roles checked by the server on every request, not just hidden buttons
- An **Activity page** with an append-only audit log of every change
- Short-lived login tokens with rotating refresh, login lockout, rate limits, and strict browser security headers (CSP, HSTS)

## Screenshots

| | |
|---|---|
| <img src="docs/images/invoice.png" alt="A tax invoice to a customer in another state, with IGST worked out per line" width="440"><br>**GST invoice:** IGST for a customer in another state, worked out line by line | <img src="docs/images/invoices.png" alt="The invoice list with draft, issued, overdue and paid invoices and their balances" width="440"><br>**Invoices:** drafts, issued, overdue and paid at a glance |
| <img src="docs/images/profit-and-loss.png" alt="The profit and loss report for the financial year, read from the ledger" width="440"><br>**Profit and loss** for any period, straight from the ledger | <img src="docs/images/balance-sheet.png" alt="The balance sheet: assets, GST liabilities and equity" width="440"><br>**Balance sheet:** assets always equal liabilities plus equity |
| <img src="docs/images/activity.png" alt="The Activity page: an audit log of invoices issued, payments recorded and journals posted" width="440"><br>**Activity:** every change, who made it and when | |

<sub>Screenshots use a fictional company and made-up figures.</sub>

## Built to production standards

| | |
|---|---|
| **Tested** | 323 backend tests on a real PostgreSQL (Testcontainers) and 148 frontend tests; key logic checked with mutation testing |
| **Continuous integration** | Every push and pull request runs the tests, lint, a production build, a secrets check and the Docker image build on GitHub Actions |
| **Continuous delivery** | Render deploys `main` automatically, but only after every check has passed |
| **Safe database changes** | Versioned Flyway migrations, plus database-level guards so the books cannot be unbalanced |
| **Observability** | Health checks, structured JSON logs, a request id on every response, Sentry error alerts and an uptime monitor |
| **Backups and security scans** | A nightly encrypted database backup kept for 30 days; Dependabot updates and CodeQL code scanning |
| **Performance tested** | 10,000 invoices through the real API, query plans read with `EXPLAIN ANALYZE`, a k6 load test of 50 simultaneous users (95% of pages under 200 ms) |
| **Runs anywhere** | One Docker image serves the app and the API, tuned to start in about 70 seconds on a 0.1-CPU free machine |

## How it works

```mermaid
flowchart LR
    Browser["Browser<br/>React 19 + Vite + Tailwind"] -->|HTTPS| Edge["Cloudflare + Render"]
    Edge --> App["Spring Boot 4.2 on Java 21<br/>serves the React app and /api"]
    App -->|JPA + Flyway| DB[("PostgreSQL 18<br/>on Neon")]
```

The backend is a **modular monolith**: one deployable application, split into feature modules (`customer`, `invoice`, `payment`, `ledger`, `audit`, ...) under `com.finbooks`. Each module owns its controllers, services, DTOs and repositories. Money is always `BigDecimal`, and the organization a request works on always comes from the login token, never from the browser.

| Layer | Technology |
|---|---|
| Frontend | React 19, Vite, React Router, Tailwind CSS, Axios, Vitest |
| Backend | Java 21, Spring Boot 4.2, Spring Security (JWT), Bean Validation, Maven |
| Data | PostgreSQL 18, Spring Data JPA (Hibernate), Flyway |
| Delivery | Docker, GitHub Actions, Render (app), Neon (database) |

More in [docs/architecture.md](docs/architecture.md).

## Quick start

Run the whole product on your own machine (needs [Docker Desktop](https://www.docker.com/products/docker-desktop/)):

1. Copy [backend/.env.example](backend/.env.example) to `backend/.env` and set two values: `DB_PASSWORD` (any password for the local database) and `JWT_SECRET` (your own random key; the [developer guide](docs/development.md) shows how to make one). Git never commits this file.
2. Start it from the repository root:

   ```powershell
   docker compose --env-file backend/.env up --build
   ```

3. Open http://localhost:8080 and choose **Create an account**.

To work on the code (run the backend and frontend separately, run the tests), follow the [developer guide](docs/development.md). To put your own copy online for free, follow the [deployment guide](docs/deployment.md).

## Documentation

| Guide | What it covers |
|---|---|
| [Developer guide](docs/development.md) | Setting up, running and testing the backend and frontend; CI |
| [Codebase guide](docs/codebase-guide.md) | Where to find what: a lookup table, module and screen maps, steps for common changes |
| [AGENTS.md](AGENTS.md) | Instructions for AI coding agents working on the project |
| [Deployment guide](docs/deployment.md) | Free hosting on Render and Neon, step by step; rollback |
| [Architecture](docs/architecture.md) | How the pieces fit together |
| [Database design](docs/database-design.md) | Tables, conventions and the ledger |
| [Decision records](docs/decisions/) | Why each big choice was made (18 records) |
| [Progress](docs/progress.md) | What is done, what is next, known issues |
| [Project guidelines](PROJECT_GUIDELINES.md) | The rules this codebase follows |

## Roadmap

- ✅ Invoicing with GST, payments, expenses, double-entry ledger, reports, teams and roles
- ✅ Production readiness: one Docker image, security hardening, audit log, free public deployment
- ✅ Performance: measured at 10,000 invoices, query plans tuned, k6 load tests, pages loaded on demand
- ✅ Works on phones: a slide-in menu, lists that fit the screen, invoice lines as cards
- 🔜 Emailing invoices to customers and storing their PDFs

## About

Fin_Books is a portfolio project, inspired by Zoho Books, built to learn full-stack development the way it is done in industry: Spring Boot and React, thorough tests, recorded design decisions and continuous delivery. It is a demonstration, not a certified accounting product: keep nothing in the live demo you cannot lose.

## Contributing and licence

Contributions are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). Fin_Books is released under the [MIT License](LICENSE).
