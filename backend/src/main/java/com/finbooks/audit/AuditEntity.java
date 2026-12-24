package com.finbooks.audit;

/** The kinds of record an audit event can point at; the frontend links each to its page. */
public enum AuditEntity {
    ORGANIZATION,
    INVOICE,
    PAYMENT,
    EXPENSE,
    JOURNAL,
    ACCOUNT,
    INVITATION,
    MEMBER
}
