package com.finbooks.customer;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

/**
 * Reusable pieces of a WHERE clause for the customer list.
 *
 * Each method returns one condition. The service combines only the ones the
 * caller asked for, so optional filters never become "WHERE ... = NULL" tricks.
 */
final class CustomerSpecifications {

    private CustomerSpecifications() {
    }

    /** WHERE organization_id = ? (always applied). */
    static Specification<Customer> belongsTo(Long organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organization").get("id"), organizationId);
    }

    /** WHERE customer_type = ? */
    static Specification<Customer> hasType(CustomerType type) {
        return (root, query, cb) -> cb.equal(root.get("customerType"), type);
    }

    /** WHERE active = ? */
    static Specification<Customer> isActive(boolean active) {
        return (root, query, cb) -> cb.equal(root.get("active"), active);
    }

    /**
     * Case-insensitive "contains" across name, company, email, phone and GSTIN:
     * WHERE lower(display_name) LIKE '%acme%' OR lower(company_name) LIKE '%acme%' OR ...
     */
    static Specification<Customer> matchesSearch(String search) {
        String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("displayName")), pattern, '\\'),
                cb.like(cb.lower(root.get("companyName")), pattern, '\\'),
                cb.like(cb.lower(root.get("email")), pattern, '\\'),
                cb.like(cb.lower(root.get("phone")), pattern, '\\'),
                cb.like(cb.lower(root.get("gstin")), pattern, '\\'));
    }

    /**
     * % and _ are wildcards in LIKE. Escape them so searching for "50%" finds the
     * text "50%" instead of matching everything that starts with 50.
     */
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
