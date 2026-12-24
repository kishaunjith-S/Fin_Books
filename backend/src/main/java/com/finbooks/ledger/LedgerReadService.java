package com.finbooks.ledger;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.time.IndianDates;
import com.finbooks.ledger.LedgerModels.AccountAmount;
import com.finbooks.ledger.LedgerModels.AccountBalance;
import com.finbooks.ledger.LedgerModels.AccountLedgerResponse;
import com.finbooks.ledger.LedgerModels.AccountsResponse;
import com.finbooks.ledger.LedgerModels.BalanceSheetResponse;
import com.finbooks.ledger.LedgerModels.LedgerLine;
import com.finbooks.ledger.LedgerModels.ProfitAndLossResponse;
import com.finbooks.ledger.LedgerModels.TrialBalanceResponse;
import com.finbooks.ledger.LedgerModels.TrialBalanceRow;
import com.finbooks.ledger.LedgerQueries.Totals;
import com.finbooks.organization.CurrentOrganizationProvider;

/**
 * The chart of accounts with balances, one account's ledger, and the reports built from the
 * ledger: trial balance, profit and loss, balance sheet. Read-only.
 */
@Service
public class LedgerReadService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final int MAX_YEARS = 5;

    private final AccountRepository accountRepository;
    private final LedgerQueries ledgerQueries;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final Clock clock;

    public LedgerReadService(AccountRepository accountRepository, LedgerQueries ledgerQueries,
            CurrentOrganizationProvider currentOrganizationProvider, Clock clock) {
        this.accountRepository = accountRepository;
        this.ledgerQueries = ledgerQueries;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.clock = clock;
    }

    /** Every account by code, with its balance as of asOf (today if null). */
    @Transactional(readOnly = true)
    public AccountsResponse accounts(LocalDate asOf) {
        LocalDate date = asOf == null ? IndianDates.today(clock) : asOf;
        return new AccountsResponse(date, balances(date));
    }

    /** Largest page of ledger lines one request may ask for. */
    static final int MAX_LEDGER_PAGE_SIZE = 500;

    /**
     * One page of an account's lines in a period, with the balance before the period, after each
     * line, and at the end. The period totals come from one sum, so they are the same on every page.
     */
    @Transactional(readOnly = true)
    public AccountLedgerResponse accountLedger(Long accountId, LocalDate from, LocalDate to, int page, int size) {
        checkPeriod(from, to);
        if (page < 0 || size < 1 || size > MAX_LEDGER_PAGE_SIZE) {
            throw new BadRequestException("page must be 0 or more and size between 1 and " + MAX_LEDGER_PAGE_SIZE);
        }
        Long org = organizationId();
        Account account = accountRepository.findByIdAndOrganizationId(accountId, org)
                .orElseThrow(() -> new ResourceNotFoundException("Account", accountId));
        AccountType type = account.getType();

        Totals before = ledgerQueries.totalsBefore(org, accountId, from);
        BigDecimal opening = normalBalance(type, before.debits(), before.credits());
        LedgerQueries.PeriodTotals period = ledgerQueries.periodTotals(org, accountId, from, to);
        BigDecimal closing = opening.add(normalBalance(type, period.debits(), period.credits()));

        List<LedgerLine> lines = new ArrayList<>();
        for (LedgerQueries.LineWithTotals row : ledgerQueries.linesPage(org, accountId, from, to, size,
                (long) page * size)) {
            LedgerLine line = row.line();
            BigDecimal balance = opening.add(normalBalance(type, row.debitsToHere(), row.creditsToHere()));
            lines.add(new LedgerLine(line.entryId(), line.date(), line.kind(), line.sourceId(), line.description(),
                    line.reversed(), line.debit(), line.credit(), money(balance)));
        }
        BigDecimal pageOpening = lines.isEmpty()
                ? (page == 0 ? opening : closing)
                : lines.get(0).balance().subtract(normalBalance(type, lines.get(0).debit(), lines.get(0).credit()));
        int totalPages = (int) ((period.lines() + size - 1) / size);

        AccountBalance summary = balanceOf(account, period.debits(), period.credits(), closing.subtract(opening));
        return new AccountLedgerResponse(summary, from, to, money(opening), money(pageOpening), lines, money(closing),
                page, size, period.lines(), totalPages);
    }

    /**
     * Every account with a balance, its net amount in the debit or credit column. The two
     * column totals are always equal: each entry adds as much to one as to the other.
     */
    @Transactional(readOnly = true)
    public TrialBalanceResponse trialBalance(LocalDate asOf) {
        LocalDate date = asOf == null ? IndianDates.today(clock) : asOf;
        List<TrialBalanceRow> rows = balances(date).stream()
                .filter(b -> b.debits().compareTo(b.credits()) != 0)
                .map(b -> {
                    BigDecimal net = b.debits().subtract(b.credits());
                    return new TrialBalanceRow(b.id(), b.code(), b.name(), b.type(),
                            net.signum() > 0 ? money(net) : ZERO, net.signum() < 0 ? money(net.negate()) : ZERO);
                })
                .toList();
        return new TrialBalanceResponse(date, rows, money(sum(rows, TrialBalanceRow::debit)),
                money(sum(rows, TrialBalanceRow::credit)));
    }

    /** Income and expense accounts with lines in the period; profit = income - expenses. */
    @Transactional(readOnly = true)
    public ProfitAndLossResponse profitAndLoss(LocalDate from, LocalDate to) {
        checkPeriod(from, to);
        List<AccountBalance> period = balances(ledgerQueries.totalsBetween(organizationId(), from, to));
        List<AccountAmount> income = amounts(period, AccountType.INCOME);
        List<AccountAmount> expenses = amounts(period, AccountType.EXPENSE);
        BigDecimal totalIncome = money(sum(income, AccountAmount::amount));
        BigDecimal totalExpenses = money(sum(expenses, AccountAmount::amount));
        return new ProfitAndLossResponse(from, to, income, totalIncome, expenses, totalExpenses,
                totalIncome.subtract(totalExpenses));
    }

    /** Assets, liabilities and equity as of asOf (today if null), with the profit to date. */
    @Transactional(readOnly = true)
    public BalanceSheetResponse balanceSheet(LocalDate asOf) {
        LocalDate date = asOf == null ? IndianDates.today(clock) : asOf;
        List<AccountBalance> all = balances(date);
        List<AccountAmount> assets = amounts(all, AccountType.ASSET);
        List<AccountAmount> liabilities = amounts(all, AccountType.LIABILITY);
        List<AccountAmount> equity = amounts(all, AccountType.EQUITY);
        BigDecimal profitToDate = sum(amounts(all, AccountType.INCOME), AccountAmount::amount)
                .subtract(sum(amounts(all, AccountType.EXPENSE), AccountAmount::amount));
        BigDecimal totalLiabilities = money(sum(liabilities, AccountAmount::amount));
        BigDecimal totalEquity = money(sum(equity, AccountAmount::amount).add(profitToDate));
        return new BalanceSheetResponse(date, assets, money(sum(assets, AccountAmount::amount)), liabilities,
                totalLiabilities, equity, money(profitToDate), totalEquity, totalLiabilities.add(totalEquity));
    }

    // --- helpers ---

    private List<AccountBalance> balances(LocalDate asOf) {
        return balances(ledgerQueries.totalsAsOf(organizationId(), asOf));
    }

    /** Every account of the organization with the given totals (zero for an account not in them). */
    private List<AccountBalance> balances(List<Totals> totalsList) {
        Map<Long, Totals> totals = totalsList.stream()
                .collect(Collectors.toMap(Totals::accountId, Function.identity()));
        return accountRepository.findByOrganizationIdOrderByCodeAsc(organizationId()).stream()
                .map(account -> {
                    Totals t = totals.getOrDefault(account.getId(),
                            new Totals(account.getId(), BigDecimal.ZERO, BigDecimal.ZERO));
                    return balanceOf(account, t.debits(), t.credits(),
                            normalBalance(account.getType(), t.debits(), t.credits()));
                })
                .toList();
    }

    /** The accounts of one type with a non-zero balance, by code. */
    private static List<AccountAmount> amounts(List<AccountBalance> balances, AccountType type) {
        return balances.stream()
                .filter(b -> b.type() == type && b.balance().signum() != 0)
                .map(b -> new AccountAmount(b.id(), b.code(), b.name(), b.balance()))
                .toList();
    }

    private static void checkPeriod(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BadRequestException("'from' must not be after 'to'");
        }
        if (from.plusYears(MAX_YEARS).isBefore(to)) {
            throw new BadRequestException("A period can cover at most " + MAX_YEARS + " years");
        }
    }

    private static AccountBalance balanceOf(Account account, BigDecimal debits, BigDecimal credits, BigDecimal balance) {
        return new AccountBalance(account.getId(), account.getCode(), account.getName(), account.getType(),
                account.getSystemKey(), account.getExpenseCategoryId(), account.isActive(), money(debits), money(credits), money(balance));
    }

    /** Debits minus credits for assets and expenses; credits minus debits for the rest. */
    static BigDecimal normalBalance(AccountType type, BigDecimal debits, BigDecimal credits) {
        return type.isDebitNormal() ? debits.subtract(credits) : credits.subtract(debits);
    }

    private static <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> field) {
        return rows.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private Long organizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }
}
