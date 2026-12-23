package com.finbooks.reports;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.reports.ReportModels.AgingResponse;
import com.finbooks.reports.ReportModels.AgingRow;
import com.finbooks.reports.ReportModels.CategoryAmount;
import com.finbooks.reports.ReportModels.CustomerSales;
import com.finbooks.reports.ReportModels.DashboardResponse;
import com.finbooks.reports.ReportModels.GstMonth;
import com.finbooks.reports.ReportModels.GstSummaryResponse;
import com.finbooks.reports.ReportModels.ItemSales;
import com.finbooks.reports.ReportModels.MonthlyFigures;
import com.finbooks.reports.ReportModels.ProfitAndLossResponse;
import com.finbooks.reports.ReportModels.SalesByCustomerResponse;
import com.finbooks.reports.ReportModels.SalesByItemResponse;

/**
 * The dashboard and the reports, for the current organization. Read-only.
 *
 * Sales are counted when invoiced (accrual), before GST: GST is collected for the government,
 * not income. Cash received is shown separately, by payment date. Profit here is simply
 * sales minus expenses; the double-entry version comes with the ledger in Phase 9.
 */
@Service
public class ReportService {

    /** Dates in reports are Indian dates: "today" at 00:30 in Mumbai is not yesterday. */
    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final int MAX_YEARS = 5;
    private static final int DASHBOARD_LIST_SIZE = 5;

    private final ReportRepository reportRepository;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final Clock clock;

    public ReportService(ReportRepository reportRepository, CurrentOrganizationProvider currentOrganizationProvider,
            Clock clock) {
        this.reportRepository = reportRepository;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard() {
        Long org = organizationId();
        LocalDate today = today();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate financialYearStart = financialYearStart(today);
        LocalDate chartStart = monthStart.minusMonths(11);

        // One query per figure over the 12 months; this month and the year are read from them.
        Map<LocalDate, BigDecimal> sales = reportRepository.salesByMonth(org, chartStart, today);
        Map<LocalDate, BigDecimal> expenses = reportRepository.expensesByMonth(org, chartStart, today);
        Map<LocalDate, BigDecimal> received = reportRepository.receivedByMonth(org, chartStart, today);

        List<MonthlyFigures> months = months(chartStart, today).stream()
                .map(month -> new MonthlyFigures(month, amount(sales, month), amount(expenses, month),
                        amount(received, month)))
                .toList();

        // The financial year began at most 11 months ago (the last 1 April), so all its months
        // are inside the chart's 12 and can be added up from the same numbers.
        BigDecimal yearSales = sumFrom(sales, financialYearStart);
        BigDecimal yearExpenses = sumFrom(expenses, financialYearStart);

        BigDecimal[] owed = reportRepository.receivables(org, today);
        return new DashboardResponse(today, financialYearStart, money(owed[0]), money(owed[1]), owed[2].longValue(),
                amount(sales, monthStart), amount(received, monthStart), amount(expenses, monthStart),
                money(yearSales.subtract(yearExpenses)), months,
                reportRepository.overdueInvoices(org, today, DASHBOARD_LIST_SIZE),
                reportRepository.recentPayments(org, DASHBOARD_LIST_SIZE));
    }

    @Transactional(readOnly = true)
    public ProfitAndLossResponse profitAndLoss(LocalDate from, LocalDate to) {
        checkPeriod(from, to);
        Long org = organizationId();
        BigDecimal sales = money(reportRepository.salesTotal(org, from, to));
        List<CategoryAmount> expenses = reportRepository.expensesByCategory(org, from, to);
        BigDecimal totalExpenses = money(sum(expenses, CategoryAmount::amount));
        return new ProfitAndLossResponse(from, to, sales, expenses, totalExpenses, sales.subtract(totalExpenses));
    }

    /** As of today only: amounts paid are stored as they are now, not as they were on an earlier date. */
    @Transactional(readOnly = true)
    public AgingResponse receivablesAging() {
        LocalDate today = today();
        List<AgingRow> rows = reportRepository.aging(organizationId(), today);
        AgingRow totals = new AgingRow(null, null, money(sum(rows, AgingRow::notYetDue)),
                money(sum(rows, AgingRow::days1To30)), money(sum(rows, AgingRow::days31To60)),
                money(sum(rows, AgingRow::days61To90)), money(sum(rows, AgingRow::over90)),
                money(sum(rows, AgingRow::total)));
        return new AgingResponse(today, rows, totals);
    }

    @Transactional(readOnly = true)
    public SalesByCustomerResponse salesByCustomer(LocalDate from, LocalDate to) {
        checkPeriod(from, to);
        List<CustomerSales> rows = reportRepository.salesByCustomer(organizationId(), from, to);
        CustomerSales totals = new CustomerSales(null, null,
                rows.stream().mapToLong(CustomerSales::invoiceCount).sum(),
                money(sum(rows, CustomerSales::sales)), money(sum(rows, CustomerSales::tax)),
                money(sum(rows, CustomerSales::total)));
        return new SalesByCustomerResponse(from, to, rows, totals);
    }

    @Transactional(readOnly = true)
    public SalesByItemResponse salesByItem(LocalDate from, LocalDate to) {
        checkPeriod(from, to);
        List<ItemSales> rows = reportRepository.salesByItem(organizationId(), from, to);
        return new SalesByItemResponse(from, to, rows, money(sum(rows, ItemSales::sales)));
    }

    /** Net = output tax - input tax: positive means GST to pay, negative means credit carried forward. */
    @Transactional(readOnly = true)
    public GstSummaryResponse gstSummary(LocalDate from, LocalDate to) {
        checkPeriod(from, to);
        Long org = organizationId();
        Map<LocalDate, BigDecimal[]> output = reportRepository.outputGstByMonth(org, from, to);
        Map<LocalDate, BigDecimal[]> input = reportRepository.inputGstByMonth(org, from, to);
        BigDecimal[] none = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};

        List<GstMonth> months = months(from, to).stream()
                .map(month -> gstMonth(month, output.getOrDefault(month, none), input.getOrDefault(month, none)))
                .toList();
        GstMonth totals = gstMonth(null,
                new BigDecimal[] {sum(months, GstMonth::outputCgst), sum(months, GstMonth::outputSgst),
                    sum(months, GstMonth::outputIgst)},
                new BigDecimal[] {sum(months, GstMonth::inputCgst), sum(months, GstMonth::inputSgst),
                    sum(months, GstMonth::inputIgst)});
        return new GstSummaryResponse(from, to, months, totals);
    }

    // --- helpers ---

    /** India's financial year starts on 1 April: 15 March 2027 is in the year from 1 April 2026. */
    static LocalDate financialYearStart(LocalDate date) {
        int year = date.getMonthValue() >= Month.APRIL.getValue() ? date.getYear() : date.getYear() - 1;
        return LocalDate.of(year, Month.APRIL, 1);
    }

    private static GstMonth gstMonth(LocalDate month, BigDecimal[] out, BigDecimal[] in) {
        BigDecimal outputTotal = out[0].add(out[1]).add(out[2]);
        BigDecimal inputTotal = in[0].add(in[1]).add(in[2]);
        return new GstMonth(month, money(out[0]), money(out[1]), money(out[2]), money(outputTotal),
                money(in[0]), money(in[1]), money(in[2]), money(inputTotal), money(outputTotal.subtract(inputTotal)));
    }

    private static void checkPeriod(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BadRequestException("'from' must not be after 'to'");
        }
        if (from.plusYears(MAX_YEARS).isBefore(to)) {
            throw new BadRequestException("A report can cover at most " + MAX_YEARS + " years");
        }
    }

    /** The first day of every month from from's month to to's month. */
    private static List<LocalDate> months(LocalDate from, LocalDate to) {
        List<LocalDate> months = new ArrayList<>();
        LocalDate month = from.withDayOfMonth(1);
        long count = ChronoUnit.MONTHS.between(month, to.withDayOfMonth(1)) + 1;
        for (int i = 0; i < count; i++) {
            months.add(month.plusMonths(i));
        }
        return months;
    }

    private static BigDecimal amount(Map<LocalDate, BigDecimal> byMonth, LocalDate month) {
        return money(byMonth.getOrDefault(month, BigDecimal.ZERO));
    }

    private static BigDecimal sumFrom(Map<LocalDate, BigDecimal> byMonth, LocalDate start) {
        return byMonth.entrySet().stream()
                .filter(entry -> !entry.getKey().isBefore(start))
                .map(Map.Entry::getValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> field) {
        return rows.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Always two decimals, so 0 is sent as 0.00 like every other amount. */
    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(INDIA));
    }

    private Long organizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }
}
