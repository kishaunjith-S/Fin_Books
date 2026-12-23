package com.finbooks.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The JSON shapes of the ledger's read endpoints. */
public final class LedgerModels {

    private LedgerModels() {
    }

    /**
     * An account and its totals up to a date. balance is on the account's normal side:
     * money in Bank is a positive asset, GST owed a positive liability.
     */
    public record AccountBalance(Long id, String code, String name, AccountType type, SystemAccount systemKey,
            boolean active, BigDecimal debits, BigDecimal credits, BigDecimal balance) {
    }

    public record AccountsResponse(LocalDate asOf, List<AccountBalance> accounts) {
    }

    /** One line in an account's ledger, with the balance after it. */
    public record LedgerLine(Long entryId, LocalDate date, EntryKind kind, Long sourceId, String description,
            boolean reversed, BigDecimal debit, BigDecimal credit, BigDecimal balance) {
    }

    public record AccountLedgerResponse(AccountBalance account, LocalDate from, LocalDate to,
            BigDecimal openingBalance, List<LedgerLine> lines, BigDecimal closingBalance) {
    }

    /** One trial balance row: the account's net balance in the debit or the credit column. */
    public record TrialBalanceRow(Long accountId, String code, String name, AccountType type, BigDecimal debit,
            BigDecimal credit) {
    }

    public record TrialBalanceResponse(LocalDate asOf, List<TrialBalanceRow> rows, BigDecimal totalDebit,
            BigDecimal totalCredit) {
    }
}
