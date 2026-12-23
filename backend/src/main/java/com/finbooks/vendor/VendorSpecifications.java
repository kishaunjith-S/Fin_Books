package com.finbooks.vendor;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

/** Reusable WHERE-clause pieces for the vendor list. The service combines only those requested. */
final class VendorSpecifications {

    private VendorSpecifications() {
    }

    /** WHERE organization_id = ? (always applied). */
    static Specification<Vendor> belongsTo(Long organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organization").get("id"), organizationId);
    }

    /** WHERE active = ? */
    static Specification<Vendor> isActive(boolean active) {
        return (root, query, cb) -> cb.equal(root.get("active"), active);
    }

    /** Case-insensitive "contains" across name, company, contact person, email, phone and GSTIN. */
    static Specification<Vendor> matchesSearch(String search) {
        String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("displayName")), pattern, '\\'),
                cb.like(cb.lower(root.get("companyName")), pattern, '\\'),
                cb.like(cb.lower(root.get("contactPerson")), pattern, '\\'),
                cb.like(cb.lower(root.get("email")), pattern, '\\'),
                cb.like(cb.lower(root.get("phone")), pattern, '\\'),
                cb.like(cb.lower(root.get("gstin")), pattern, '\\'));
    }

    /** % and _ are LIKE wildcards; escape them so they are searched as plain text. */
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
