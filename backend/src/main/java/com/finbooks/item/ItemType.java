package com.finbooks.item;

/**
 * Stored as text ('GOODS', 'SERVICE') in items.item_type.
 * Decides the kind of GST code: HSN for goods, SAC (starting with 99) for services.
 */
public enum ItemType {
    GOODS,
    SERVICE
}
