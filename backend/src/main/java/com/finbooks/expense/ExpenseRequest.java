package com.finbooks.expense;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.finbooks.common.payment.PaymentMode;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST and PUT /api/expenses. The amount is before tax; the backend works out the
 * tax. There are no tax or total fields: anything the client sent there would be ignored.
 */
public record ExpenseRequest(

        @NotNull
        LocalDate expenseDate,

        @NotNull
        Long categoryId,

        Long vendorId,

        @Size(max = 200)
        String description,

        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 13, fraction = 2)
        BigDecimal amount,

        @NotNull
        @DecimalMin("0")
        @DecimalMax("100")
        @Digits(integer = 3, fraction = 2)
        BigDecimal gstRate,

        @NotNull
        PaymentMode mode,

        @Size(max = 50)
        String reference,

        @Size(max = 500)
        String notes) {
}
