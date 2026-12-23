package com.finbooks.payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.finbooks.common.payment.PaymentMode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/payments. The allocations must add up exactly to the amount
 * (checked by the service: it needs the whole list, which one annotation cannot see).
 */
public record PaymentRequest(

        @NotNull
        Long customerId,

        @NotNull
        LocalDate paymentDate,

        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 13, fraction = 2)
        BigDecimal amount,

        @NotNull
        PaymentMode mode,

        @Size(max = 50)
        String reference,

        @Size(max = 500)
        String notes,

        @NotEmpty
        @Size(max = 100)
        @Valid
        List<PaymentAllocationRequest> allocations) {
}
