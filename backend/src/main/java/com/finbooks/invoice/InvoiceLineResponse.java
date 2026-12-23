package com.finbooks.invoice;

import java.math.BigDecimal;

public record InvoiceLineResponse(
        Long id,
        int lineNumber,
        Long itemId,
        String name,
        String description,
        String hsnSacCode,
        String unit,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal gstRate,
        BigDecimal amount,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount) {

    public static InvoiceLineResponse from(InvoiceLine line) {
        return new InvoiceLineResponse(
                line.getId(),
                line.getLineNumber(),
                // getId() on a lazy proxy does not load the item: the id is already known.
                line.getItem() == null ? null : line.getItem().getId(),
                line.getName(),
                line.getDescription(),
                line.getHsnSacCode(),
                line.getUnit(),
                line.getQuantity(),
                line.getUnitPrice(),
                line.getGstRate(),
                line.getAmount(),
                line.getCgstAmount(),
                line.getSgstAmount(),
                line.getIgstAmount());
    }
}
