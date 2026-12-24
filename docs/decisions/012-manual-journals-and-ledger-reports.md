# 012: Manual journals, accounts people add, and reports read from the ledger

Date: 2026-12-24 · Status: Accepted

## Context
After Phase 9a (ADR 011) only invoices, payments and expenses could write to the ledger. There was no way to record opening balances, money the owner puts in, a loan or GST paid to the government, so Cash could go negative and there was no balance sheet. The profit and loss still added up invoices and expenses (ADR 010), so anything else that earned or cost money was missing from it.

## Decision
- **Manual journals** (`POST /api/journals`) are journal entries of kind `MANUAL`, with no record behind them. Each one needs:
  - a date and a description
  - 2 to 50 lines, each a debit or a credit above zero
  - debits equal to credits

  The service checks all of this and gives readable messages ("Line 2: ..."); the V14 triggers check balance again at commit.
- **Accounts receivable cannot be used in a manual journal.** It only follows invoices and payments, so it always equals what customers owe and the aging report agrees with it. Every other account can be used, the GST accounts included (GST paid to the government is a manual journal).
- **A manual journal is never edited.** `POST /api/journals/{id}/reverse` posts a `MANUAL_REVERSED` entry dated like the original, the same rule as ADR 011. An entry can be reversed once only (unique index). Entries of invoices, payments and expenses are not reversed here: voiding the invoice or deleting the payment does that.
- **Accounts people add** (`POST /api/accounts`): code, name and one of the five types. Code and name can be changed later; the type never changes, since it decides which side of the books the account is on.
- **Deactivating an account** stops it being used in new manual journals. Its lines and balance stay in every report.
- **The app's own accounts can't be edited, renamed or deactivated by hand.** These are the system accounts and each expense category's account; a category's account follows its category. The service refuses, and V15 adds a check so system and category accounts are always active.
- **The profit and loss comes from the ledger**: income and expense accounts with lines in the period, so manual journals count. It replaces ADR 010's invoice-based version at the same URL. The dashboard's profit for the financial year reads the same figure. Sales and expenses by month on the dashboard still come from invoices and expenses: they are counts of documents, not ledger figures.
- **The balance sheet** (`GET /api/reports/balance-sheet?asOf=`) lists assets, liabilities and equity as of a date. Without closing entries, all profit to date (income minus expenses since the start) is shown as its own equity line. Assets then always equal liabilities plus equity.

## Consequences
- Opening balances and owner's capital can be recorded, so Cash no longer has to go negative.
- One source of truth for profit: the profit and loss, the dashboard and the balance sheet cannot disagree.
- The profit and loss lists accounts (Sales, Rent, ...) rather than invoices and categories. Each category has its own account, so nothing is lost.
- Still missing:
  - no record of who posted a manual journal
  - no closing of a financial year (profit is not moved into a retained-earnings account)
  - no locked periods
