package com.finbooks.expense;

import java.math.BigDecimal;

/**
 * The tax on an expense, worked out exactly as saving would. gstRate is the rate charged:
 * 0 when the vendor has no GSTIN, whatever rate was asked for.
 */
public record ExpenseTaxResponse(
        BigDecimal amount,
        BigDecimal gstRate,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal total) {

    static ExpenseTaxResponse from(Expense expense) {
        return new ExpenseTaxResponse(expense.getAmount(), expense.getGstRate(), expense.getCgstAmount(),
                expense.getSgstAmount(), expense.getIgstAmount(), expense.getTotal());
    }
}
