# 011: A double-entry ledger, posted by the services, corrected only by reversals

Date: 2026-12-23 · Status: Accepted

## Context
Until Phase 9, invoices, payments and expenses each kept their own amounts, and reports added them up (ADR 010). That cannot give a balance sheet, cannot show where money moved, and has nothing to check itself against. Phase 9 adds a ledger: every financial event becomes a journal entry whose debits equal its credits.

## Decision
- **Chart of accounts per organization** (`accounts`, V14): eleven system accounts the app posts to (Cash, Bank, Accounts receivable, Input and Output CGST/SGST/IGST, Owner's capital, Sales) and one expense account per expense category (5000, 5010, ...), renamed and deleted with its category. Sign-up creates them; V14 created them for existing organizations.
- **Posting from the services, in the same transaction** (`LedgerService.post`, `Propagation.MANDATORY`): issuing an invoice and its entry are saved together or not at all. Rules:
  - invoice issued: Dr Receivable (total) / Cr Sales (before GST), Cr Output GST
  - payment received: Dr Cash (mode CASH) or Bank / Cr Receivable
  - expense: Dr its category's account, Dr Input GST / Cr Cash or Bank
  - zero lines are left out; an all-zero entry is not posted
  Spring events were considered (looser coupling) but rejected: a missing listener would fail silently.
- **Entries never change.** Voiding an invoice, deleting a payment or expense, or changing an expense's figures posts a reversing entry (debits and credits swapped) that points at the entry it reverses. A reversal is **dated like the entry it reverses** ("this never happened"), so every period stays as if the mistake had not been made, and the ledger's profit equals ADR 010's report. `created_at` keeps when it was made. An expense edit that changes no figure posts nothing.
- **The database guards the books** as well as Java:
  - a deferred constraint trigger checks, at commit, that every entry has at least two lines and balances
  - each line is a debit or a credit, above zero
  - composite foreign keys keep a line's entry and account in the same organization
  - triggers refuse UPDATE and DELETE on entries and lines; the only way to delete is `purge_organization_ledger(org)`, for removing a whole organization (the tests use it to clean up)
- **Existing records were posted by the V14 migration**, in SQL, with the same rules; the migration checks every entry before it finishes.
- **Reading the ledger** in SQL (`LedgerQueries`): balances as of a date, one account's lines with a running balance, and the trial balance.

## Consequences
- The books can be checked: the trial balance always balances, receivables equal unpaid invoices, and the ledger's profit equals the invoice-based report (`LedgerFlowTest`).
- Every posting rule lives twice (Java and the V14 backfill); after V14 only Java posts.
- Until manual journals (9b), there is no way to record opening balances or the owner's capital, so Cash can go negative.
- No period closing: a reversal can still land in a month that was already reported.
