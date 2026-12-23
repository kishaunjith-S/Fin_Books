package com.finbooks.item;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

/** Reusable WHERE-clause pieces for the item list. The service combines only those requested. */
final class ItemSpecifications {

    private ItemSpecifications() {
    }

    /** WHERE organization_id = ? (always applied). */
    static Specification<Item> belongsTo(Long organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organization").get("id"), organizationId);
    }

    /** WHERE item_type = ? */
    static Specification<Item> hasType(ItemType type) {
        return (root, query, cb) -> cb.equal(root.get("itemType"), type);
    }

    /** WHERE active = ? */
    static Specification<Item> isActive(boolean active) {
        return (root, query, cb) -> cb.equal(root.get("active"), active);
    }

    /** Case-insensitive "contains" across name, SKU and HSN/SAC code. */
    static Specification<Item> matchesSearch(String search) {
        String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("name")), pattern, '\\'),
                cb.like(cb.lower(root.get("sku")), pattern, '\\'),
                cb.like(root.get("hsnSacCode"), pattern, '\\'));
    }

    /** % and _ are LIKE wildcards; escape them so they are searched as plain text. */
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
