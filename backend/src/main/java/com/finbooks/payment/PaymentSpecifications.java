package com.finbooks.payment;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import com.finbooks.common.payment.PaymentMode;

/** Reusable WHERE conditions for the payment list (combined with Specification.allOf). */
final class PaymentSpecifications {

    private PaymentSpecifications() {
    }

    static Specification<Payment> belongsTo(Long organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organization").get("id"), organizationId);
    }

    static Specification<Payment> forCustomer(Long customerId) {
        return (root, query, cb) -> cb.equal(root.get("customer").get("id"), customerId);
    }

    static Specification<Payment> hasMode(PaymentMode mode) {
        return (root, query, cb) -> cb.equal(root.get("mode"), mode);
    }

    /** Case-insensitive "contains" on the reference (UTR, cheque number) and the customer's name. */
    static Specification<Payment> matchesSearch(String search) {
        String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("reference")), pattern, '\\'),
                cb.like(cb.lower(root.get("customer").get("displayName")), pattern, '\\'));
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
