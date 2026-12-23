package com.finbooks.item;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/items and PUT /api/items/{id}.
 * Optional text fields may be empty; the service stores empty text as NULL.
 * The rule "a SERVICE code starts with 99" involves two fields, so the service checks it.
 */
public record ItemRequest(

        @NotNull
        ItemType itemType,

        @NotBlank
        @Size(max = 150)
        String name,

        @Size(max = 50)
        String sku,

        @Size(max = 500)
        String description,

        @Size(max = 20)
        String unit,

        @Pattern(regexp = "^$|^[0-9]{4}([0-9]{2}){0,2}$", message = "must be 4, 6 or 8 digits")
        String hsnSacCode,

        // BigDecimal, never double: money must be exact. @Digits matches NUMERIC(15,2).
        @NotNull
        @DecimalMin("0.00")
        @Digits(integer = 13, fraction = 2)
        BigDecimal sellingPrice,

        @NotNull
        @DecimalMin("0.00")
        @DecimalMax("100.00")
        @Digits(integer = 3, fraction = 2)
        BigDecimal gstRate) {
}
