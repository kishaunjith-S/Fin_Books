package com.finbooks.ledger;

/** What a journal entry records (V14 ck_journal_entries_kind). */
public enum EntryKind {
    INVOICE_ISSUED,
    INVOICE_VOIDED,
    PAYMENT_RECEIVED,
    PAYMENT_DELETED,
    EXPENSE_RECORDED,
    EXPENSE_REVERSED,
    MANUAL
}
