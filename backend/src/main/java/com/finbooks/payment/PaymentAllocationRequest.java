package com.finbooks.payment;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/** One share of a payment: this much goes to this invoice. */
public record PaymentAllocationRequest(

        @NotNull
        Long invoiceId,

        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 13, fraction = 2)
        BigDecimal amount) {
}
