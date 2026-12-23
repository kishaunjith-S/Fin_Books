package com.finbooks.item;

import java.math.BigDecimal;
import java.time.Instant;

/** What the item endpoints return. The organization is left out: it is always the caller's own. */
public record ItemResponse(
        Long id,
        ItemType itemType,
        String name,
        String sku,
        String description,
        String unit,
        String hsnSacCode,
        BigDecimal sellingPrice,
        BigDecimal gstRate,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static ItemResponse from(Item item) {
        return new ItemResponse(
                item.getId(),
                item.getItemType(),
                item.getName(),
                item.getSku(),
                item.getDescription(),
                item.getUnit(),
                item.getHsnSacCode(),
                item.getSellingPrice(),
                item.getGstRate(),
                item.isActive(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
