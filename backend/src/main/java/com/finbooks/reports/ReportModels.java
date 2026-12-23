package com.finbooks.reports;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The JSON shapes of the dashboard and reports, kept together because each is small.
 * All money is before GST unless the name says otherwise (receivables and balances include
 * GST: that is what customers owe).
 */
public final class ReportModels {

    private ReportModels() {
    }

    /** One month (its first day) of the dashboard chart. */
    public record MonthlyFigures(LocalDate month, BigDecimal sales, BigDecimal expenses, BigDecimal received) {
    }

    public record OverdueInvoice(Long id, String invoiceNumber, String customerName, LocalDate dueDate,
            long daysOverdue, BigDecimal balanceDue) {
    }

    public record RecentPayment(Long id, LocalDate paymentDate, String customerName, BigDecimal amount) {
    }

    public record DashboardResponse(
            LocalDate today,
            LocalDate financialYearStart,
            BigDecimal receivables,
            BigDecimal overdue,
            long overdueCount,
            BigDecimal salesThisMonth,
            BigDecimal receivedThisMonth,
            BigDecimal expensesThisMonth,
            BigDecimal profitThisFinancialYear,
            List<MonthlyFigures> lastTwelveMonths,
            List<OverdueInvoice> overdueInvoices,
            List<RecentPayment> recentPayments) {
    }

    public record CategoryAmount(Long categoryId, String name, BigDecimal amount) {
    }

    public record ProfitAndLossResponse(LocalDate from, LocalDate to, BigDecimal sales, List<CategoryAmount> expenses,
            BigDecimal totalExpenses, BigDecimal profit) {
    }

    /** What one customer owes, split by how late it is. customerId and name are null on the totals row. */
    public record AgingRow(Long customerId, String customerName, BigDecimal notYetDue, BigDecimal days1To30,
            BigDecimal days31To60, BigDecimal days61To90, BigDecimal over90, BigDecimal total) {
    }

    public record AgingResponse(LocalDate asOf, List<AgingRow> customers, AgingRow totals) {
    }

    public record CustomerSales(Long customerId, String customerName, long invoiceCount, BigDecimal sales,
            BigDecimal tax, BigDecimal total) {
    }

    public record SalesByCustomerResponse(LocalDate from, LocalDate to, List<CustomerSales> customers,
            CustomerSales totals) {
    }

    /** itemId is null for one-off lines typed on an invoice (grouped by their name). */
    public record ItemSales(Long itemId, String name, BigDecimal quantity, BigDecimal sales) {
    }

    public record SalesByItemResponse(LocalDate from, LocalDate to, List<ItemSales> items, BigDecimal totalSales) {
    }

    /** GST charged on invoices (output) against GST paid on expenses (input), for one month. */
    public record GstMonth(LocalDate month, BigDecimal outputCgst, BigDecimal outputSgst, BigDecimal outputIgst,
            BigDecimal outputTotal, BigDecimal inputCgst, BigDecimal inputSgst, BigDecimal inputIgst,
            BigDecimal inputTotal, BigDecimal net) {
    }

    public record GstSummaryResponse(LocalDate from, LocalDate to, List<GstMonth> months, GstMonth totals) {
    }
}
