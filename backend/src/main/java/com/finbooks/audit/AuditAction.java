package com.finbooks.audit;

/**
 * What happened. The record it happened to is named by AuditEvent.entityType and entityId.
 * Stored by name, so a new action is a new constant here and nothing else.
 */
public enum AuditAction {
    ORGANIZATION_CREATED,
    ORGANIZATION_UPDATED,
    INVOICE_ISSUED,
    INVOICE_VOIDED,
    INVOICE_DELETED,
    PAYMENT_RECORDED,
    PAYMENT_DELETED,
    EXPENSE_RECORDED,
    EXPENSE_UPDATED,
    EXPENSE_DELETED,
    JOURNAL_POSTED,
    JOURNAL_REVERSED,
    ACCOUNT_ADDED,
    ACCOUNT_UPDATED,
    ACCOUNT_DEACTIVATED,
    ACCOUNT_REACTIVATED,
    MEMBER_INVITED,
    INVITATION_CANCELLED,
    MEMBER_JOINED,
    MEMBER_ROLE_CHANGED,
    MEMBER_REMOVED
}
