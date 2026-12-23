package com.finbooks.invoice;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

/** Reusable WHERE-clause pieces for the invoice list. */
final class InvoiceSpecifications {

    private InvoiceSpecifications() {
    }

    static Specification<Invoice> belongsTo(Long organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organization").get("id"), organizationId);
    }

    static Specification<Invoice> hasStatus(InvoiceStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    /** Money still owed: issued and not fully paid. */
    static Specification<Invoice> isUnpaid() {
        return (root, query, cb) -> root.get("status").in(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID);
    }

    static Specification<Invoice> forCustomer(Long customerId) {
        return (root, query, cb) -> cb.equal(root.get("customer").get("id"), customerId);
    }

    /** Case-insensitive "contains" on the invoice number and the copied customer name. */
    static Specification<Invoice> matchesSearch(String search) {
        String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("invoiceNumber")), pattern, '\\'),
                cb.like(cb.lower(root.get("customerName")), pattern, '\\'));
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
