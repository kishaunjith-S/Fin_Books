package com.finbooks.invoice;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * One line in an invoice request. With an itemId, any field left empty is copied from the
 * item (name, description, code, unit, price, rate); filled fields override it for this
 * invoice only. Without an itemId, name, unitPrice and gstRate are required.
 * No amounts: the backend calculates them.
 */
public record InvoiceLineRequest(

        Long itemId,

        @Size(max = 150)
        String name,

        @Size(max = 500)
        String description,

        @Pattern(regexp = "^$|^[0-9]{4}([0-9]{2}){0,2}$", message = "must be 4, 6 or 8 digits")
        String hsnSacCode,

        @Size(max = 20)
        String unit,

        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 9, fraction = 3)
        BigDecimal quantity,

        @DecimalMin("0.00")
        @Digits(integer = 13, fraction = 2)
        BigDecimal unitPrice,

        @DecimalMin("0.00")
        @DecimalMax("100.00")
        @Digits(integer = 3, fraction = 2)
        BigDecimal gstRate) {
}
