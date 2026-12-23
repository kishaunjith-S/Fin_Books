package com.finbooks.expense;

import java.time.LocalDate;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.JoinType;

/** Reusable WHERE-clause pieces for the expense list. */
final class ExpenseSpecifications {

    private ExpenseSpecifications() {
    }

    static Specification<Expense> belongsTo(Long organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organization").get("id"), organizationId);
    }

    static Specification<Expense> inCategory(Long categoryId) {
        return (root, query, cb) -> cb.equal(root.get("category").get("id"), categoryId);
    }

    static Specification<Expense> forVendor(Long vendorId) {
        return (root, query, cb) -> cb.equal(root.get("vendor").get("id"), vendorId);
    }

    static Specification<Expense> onOrAfter(LocalDate from) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("expenseDate"), from);
    }

    static Specification<Expense> onOrBefore(LocalDate to) {
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("expenseDate"), to);
    }

    /**
     * Case-insensitive "contains" across description, reference and vendor name. A LEFT join,
     * so expenses without a vendor can still match on their description.
     */
    static Specification<Expense> matchesSearch(String search) {
        String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("description")), pattern, '\\'),
                cb.like(cb.lower(root.get("reference")), pattern, '\\'),
                cb.like(cb.lower(root.join("vendor", JoinType.LEFT).get("displayName")), pattern, '\\'));
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
