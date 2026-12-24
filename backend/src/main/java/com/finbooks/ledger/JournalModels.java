package com.finbooks.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Bodies and JSON shapes of /api/journals. */
public final class JournalModels {

    private JournalModels() {
    }

    /**
     * Body of POST /api/journals. Each line has a debit or a credit (the other left out or 0),
     * and the debits must add up to the credits: the service checks both, since they need
     * more than one field.
     */
    public record CreateJournalRequest(

            @NotNull
            LocalDate date,

            @NotBlank
            @Size(max = 200)
            String description,

            @NotNull
            @Size(min = 2, max = 50, message = "must have between 2 and 50 lines")
            @Valid
            List<JournalLineRequest> lines) {
    }

    public record JournalLineRequest(

            @NotNull
            Long accountId,

            @DecimalMin("0")
            @Digits(integer = 13, fraction = 2)
            BigDecimal debit,

            @DecimalMin("0")
            @Digits(integer = 13, fraction = 2)
            BigDecimal credit) {
    }

    /** One manual journal in the list. reversedByEntryId is set once it has been reversed. */
    public record JournalSummary(Long id, LocalDate date, EntryKind kind, String description, BigDecimal total,
            Long reversesEntryId, Long reversedByEntryId) {
    }

    public record JournalLineResponse(Long accountId, String accountCode, String accountName, AccountType accountType,
            BigDecimal debit, BigDecimal credit) {
    }

    /** Any journal entry with its lines: a manual journal, or the entry of an invoice, payment or expense. */
    public record JournalResponse(Long id, LocalDate date, EntryKind kind, Long sourceId, String description,
            Long reversesEntryId, Long reversedByEntryId, Instant createdAt, List<JournalLineResponse> lines,
            BigDecimal totalDebit, BigDecimal totalCredit) {
    }
}
