package com.finbooks.invoice;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/invoices and PUT /api/invoices/{id} (drafts only).
 * dueDate empty -> invoice date + the customer's payment terms.
 * placeOfSupply empty -> the customer's state.
 * There are no totals or customer details here on purpose: the backend works them out.
 */
public record InvoiceRequest(

        @NotNull
        Long customerId,

        // JSON "2026-12-23" -> LocalDate.
        @NotNull
        LocalDate invoiceDate,

        LocalDate dueDate,

        @Pattern(regexp = "^$|^[0-9]{2}$", message = "must be a 2-digit GST state code")
        String placeOfSupply,

        @Size(max = 1000)
        String notes,

        // @Valid checks every line's own annotations too; errors come back as "lines[0].quantity".
        @NotEmpty
        @Size(max = 200)
        @Valid
        List<InvoiceLineRequest> lines) {
}
