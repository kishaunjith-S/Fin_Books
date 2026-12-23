package com.finbooks.invoice;

/**
 * Stored as text in invoices.status.
 * DRAFT: editable, no number. ISSUED: numbered and locked. PARTIALLY_PAID / PAID: set by
 * payments (Phase 6). VOID: cancelled, keeps its number so the sequence has no gaps.
 * "Overdue" is deliberately not here: it is worked out from the due date and the balance.
 */
public enum InvoiceStatus {
    DRAFT,
    ISSUED,
    PARTIALLY_PAID,
    PAID,
    VOID
}
