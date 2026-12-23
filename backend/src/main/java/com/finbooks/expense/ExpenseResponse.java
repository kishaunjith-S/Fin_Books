package com.finbooks.expense;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.finbooks.common.payment.PaymentMode;
import com.finbooks.vendor.Vendor;

/** One expense, as the list and the form show it. */
public record ExpenseResponse(
        Long id,
        LocalDate expenseDate,
        Long categoryId,
        String categoryName,
        Long vendorId,
        String vendorName,
        String description,
        BigDecimal amount,
        BigDecimal gstRate,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal total,
        PaymentMode mode,
        String reference,
        String notes,
        Instant createdAt,
        Instant updatedAt) {

    static ExpenseResponse from(Expense expense) {
        Vendor vendor = expense.getVendor();
        return new ExpenseResponse(
                expense.getId(),
                expense.getExpenseDate(),
                expense.getCategory().getId(),
                expense.getCategory().getName(),
                vendor == null ? null : vendor.getId(),
                vendor == null ? null : vendor.getDisplayName(),
                expense.getDescription(),
                expense.getAmount(),
                expense.getGstRate(),
                expense.getCgstAmount(),
                expense.getSgstAmount(),
                expense.getIgstAmount(),
                expense.getTotal(),
                expense.getMode(),
                expense.getReference(),
                expense.getNotes(),
                expense.getCreatedAt(),
                expense.getUpdatedAt());
    }
}
