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
     * money in Bank is a positive asset, GST owed a positive liability. An account with a
     * systemKey or an expenseCategoryId is the app's own: it cannot be edited or deactivated.
     */
    public record AccountBalance(Long id, String code, String name, AccountType type, SystemAccount systemKey,
            Long expenseCategoryId, boolean active, BigDecimal debits, BigDecimal credits, BigDecimal balance) {
    }

    public record AccountsResponse(LocalDate asOf, List<AccountBalance> accounts) {
    }

    /** One line in an account's ledger, with the balance after it. */
    public record LedgerLine(Long entryId, LocalDate date, EntryKind kind, Long sourceId, String description,
            boolean reversed, BigDecimal debit, BigDecimal credit, BigDecimal balance) {
    }

    /**
     * One page of an account's ledger. openingBalance and closingBalance are the whole period's;
     * pageOpeningBalance is the balance brought forward to the page's first line (equal to
     * openingBalance on the first page). The lines' balances run across pages.
     */
    public record AccountLedgerResponse(AccountBalance account, LocalDate from, LocalDate to,
            BigDecimal openingBalance, BigDecimal pageOpeningBalance, List<LedgerLine> lines,
            BigDecimal closingBalance, int page, int size, long totalLines, int totalPages) {
    }

    /** One trial balance row: the account's net balance in the debit or the credit column. */
    public record TrialBalanceRow(Long accountId, String code, String name, AccountType type, BigDecimal debit,
            BigDecimal credit) {
    }

    /** One account's amount in a report, on its normal side (a negative amount is on the other side). */
    public record AccountAmount(Long accountId, String code, String name, BigDecimal amount) {
    }

    /**
     * Income and expense accounts in a period. Income is what the organization earned (sales
     * before GST, interest, ...), expenses what it used up; GST is neither.
     */
    public record ProfitAndLossResponse(LocalDate from, LocalDate to, List<AccountAmount> income,
            BigDecimal totalIncome, List<AccountAmount> expenses, BigDecimal totalExpenses, BigDecimal profit) {
    }

    /**
     * What the organization has (assets), owes (liabilities) and what is left for its owners
     * (equity) on a date. Profit is not moved into equity at year end (no closing entries), so
     * equity shows the profit to date on its own line. Always: totalAssets = totalLiabilitiesAndEquity.
     */
    public record BalanceSheetResponse(LocalDate asOf, List<AccountAmount> assets, BigDecimal totalAssets,
            List<AccountAmount> liabilities, BigDecimal totalLiabilities, List<AccountAmount> equity,
            BigDecimal profitToDate, BigDecimal totalEquity, BigDecimal totalLiabilitiesAndEquity) {
    }

    public record TrialBalanceResponse(LocalDate asOf, List<TrialBalanceRow> rows, BigDecimal totalDebit,
            BigDecimal totalCredit) {
    }
}
