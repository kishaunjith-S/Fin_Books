package com.finbooks.ledger;

/** What a journal entry records (V15 ck_journal_entries_kind). */
public enum EntryKind {
    INVOICE_ISSUED,
    INVOICE_VOIDED,
    PAYMENT_RECEIVED,
    PAYMENT_DELETED,
    EXPENSE_RECORDED,
    EXPENSE_REVERSED,
    MANUAL,
    MANUAL_REVERSED;

    /** Entries people write themselves, with no invoice, payment or expense behind them. */
    public boolean isManual() {
        return this == MANUAL || this == MANUAL_REVERSED;
    }
}
