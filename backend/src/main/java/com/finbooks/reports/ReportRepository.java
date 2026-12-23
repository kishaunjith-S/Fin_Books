package com.finbooks.reports;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.finbooks.reports.ReportModels.AgingRow;
import com.finbooks.reports.ReportModels.CategoryAmount;
import com.finbooks.reports.ReportModels.CustomerSales;
import com.finbooks.reports.ReportModels.ItemSales;
import com.finbooks.reports.ReportModels.OverdueInvoice;
import com.finbooks.reports.ReportModels.RecentPayment;

/**
 * The report queries, in plain SQL: PostgreSQL adds the numbers up (SUM ... GROUP BY) and
 * only the totals come back to Java. JPA is built for loading and saving entities; for
 * read-only sums like these, NamedParameterJdbcTemplate is simpler and clearer.
 *
 * Every query filters on organization_id = :org first: the same isolation rule as the rest
 * of the app, and the (organization_id, date) indexes make each one a short index range scan.
 *
 * Which invoices are sales: issued ones, paid or not. Drafts are not sales yet, and a voided
 * invoice never was one.
 */
@Repository
class ReportRepository {

    private static final String SALES_STATUSES = "('ISSUED', 'PARTIALLY_PAID', 'PAID')";
    private static final String UNPAID_STATUSES = "('ISSUED', 'PARTIALLY_PAID')";

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final NamedParameterJdbcTemplate jdbc;

    ReportRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static MapSqlParameterSource params(Long organizationId, LocalDate from, LocalDate to) {
        return new MapSqlParameterSource("org", organizationId).addValue("from", from).addValue("to", to);
    }

    // --- month by month (first day of the month -> amount) ---

    Map<LocalDate, BigDecimal> salesByMonth(Long organizationId, LocalDate from, LocalDate to) {
        return monthly("""
                SELECT date_trunc('month', invoice_date)::date AS month, SUM(subtotal) AS amount
                FROM invoices
                WHERE organization_id = :org AND status IN %s
                  AND invoice_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                GROUP BY 1""".formatted(SALES_STATUSES), params(organizationId, from, to));
    }

    Map<LocalDate, BigDecimal> expensesByMonth(Long organizationId, LocalDate from, LocalDate to) {
        return monthly("""
                SELECT date_trunc('month', expense_date)::date AS month, SUM(amount) AS amount
                FROM expenses
                WHERE organization_id = :org AND expense_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                GROUP BY 1""", params(organizationId, from, to));
    }

    Map<LocalDate, BigDecimal> receivedByMonth(Long organizationId, LocalDate from, LocalDate to) {
        return monthly("""
                SELECT date_trunc('month', payment_date)::date AS month, SUM(amount) AS amount
                FROM payments
                WHERE organization_id = :org AND payment_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                GROUP BY 1""", params(organizationId, from, to));
    }

    private Map<LocalDate, BigDecimal> monthly(String sql, MapSqlParameterSource params) {
        Map<LocalDate, BigDecimal> byMonth = new HashMap<>();
        jdbc.query(sql, params, row -> {
            byMonth.put(row.getObject("month", LocalDate.class), row.getBigDecimal("amount"));
        });
        return byMonth;
    }

    /** Output tax (on sales) per month: month -> [cgst, sgst, igst]. */
    Map<LocalDate, BigDecimal[]> outputGstByMonth(Long organizationId, LocalDate from, LocalDate to) {
        return monthlyTax("""
                SELECT date_trunc('month', invoice_date)::date AS month,
                       SUM(cgst_amount) AS cgst, SUM(sgst_amount) AS sgst, SUM(igst_amount) AS igst
                FROM invoices
                WHERE organization_id = :org AND status IN %s
                  AND invoice_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                GROUP BY 1""".formatted(SALES_STATUSES), params(organizationId, from, to));
    }

    /** Input tax (on expenses) per month: month -> [cgst, sgst, igst]. */
    Map<LocalDate, BigDecimal[]> inputGstByMonth(Long organizationId, LocalDate from, LocalDate to) {
        return monthlyTax("""
                SELECT date_trunc('month', expense_date)::date AS month,
                       SUM(cgst_amount) AS cgst, SUM(sgst_amount) AS sgst, SUM(igst_amount) AS igst
                FROM expenses
                WHERE organization_id = :org AND expense_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                GROUP BY 1""", params(organizationId, from, to));
    }

    private Map<LocalDate, BigDecimal[]> monthlyTax(String sql, MapSqlParameterSource params) {
        Map<LocalDate, BigDecimal[]> byMonth = new HashMap<>();
        jdbc.query(sql, params, row -> {
            byMonth.put(row.getObject("month", LocalDate.class), new BigDecimal[] {
                row.getBigDecimal("cgst"), row.getBigDecimal("sgst"), row.getBigDecimal("igst")});
        });
        return byMonth;
    }

    // --- what is owed ---

    /** [total owed, overdue amount, overdue invoice count], as of today. */
    BigDecimal[] receivables(Long organizationId, LocalDate today) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(total - amount_paid), 0) AS owed,
                       COALESCE(SUM(total - amount_paid) FILTER (WHERE due_date < CAST(:today AS date)), 0) AS overdue,
                       COUNT(*) FILTER (WHERE due_date < CAST(:today AS date)) AS overdue_count
                FROM invoices
                WHERE organization_id = :org AND status IN %s""".formatted(UNPAID_STATUSES),
                new MapSqlParameterSource("org", organizationId).addValue("today", today),
                (row, n) -> new BigDecimal[] {
                    row.getBigDecimal("owed"), row.getBigDecimal("overdue"), row.getBigDecimal("overdue_count")});
    }

    /** The most overdue first. */
    List<OverdueInvoice> overdueInvoices(Long organizationId, LocalDate today, int limit) {
        return jdbc.query("""
                SELECT i.id, i.invoice_number, c.display_name, i.due_date,
                       CAST(:today AS date) - i.due_date AS days_overdue, i.total - i.amount_paid AS balance
                FROM invoices i JOIN customers c ON c.id = i.customer_id
                WHERE i.organization_id = :org AND i.status IN %s AND i.due_date < CAST(:today AS date)
                ORDER BY i.due_date, i.id
                LIMIT :limit""".formatted(UNPAID_STATUSES),
                new MapSqlParameterSource("org", organizationId).addValue("today", today).addValue("limit", limit),
                (row, n) -> new OverdueInvoice(row.getLong("id"), row.getString("invoice_number"),
                        row.getString("display_name"), row.getObject("due_date", LocalDate.class),
                        row.getLong("days_overdue"), row.getBigDecimal("balance")));
    }

    List<RecentPayment> recentPayments(Long organizationId, int limit) {
        return jdbc.query("""
                SELECT p.id, p.payment_date, c.display_name, p.amount
                FROM payments p JOIN customers c ON c.id = p.customer_id
                WHERE p.organization_id = :org
                ORDER BY p.payment_date DESC, p.id DESC
                LIMIT :limit""",
                new MapSqlParameterSource("org", organizationId).addValue("limit", limit),
                (row, n) -> new RecentPayment(row.getLong("id"), row.getObject("payment_date", LocalDate.class),
                        row.getString("display_name"), row.getBigDecimal("amount")));
    }

    /**
     * Each customer's unpaid balances, by days past the due date: 0 or less is "not yet due"
     * (due today counts as not yet due), then 1-30, 31-60, 61-90 and over 90.
     */
    List<AgingRow> aging(Long organizationId, LocalDate today) {
        return jdbc.query("""
                WITH open_invoices AS (
                    SELECT customer_id, total - amount_paid AS balance, CAST(:today AS date) - due_date AS days
                    FROM invoices
                    WHERE organization_id = :org AND status IN %s
                )
                SELECT c.id, c.display_name,
                       SUM(balance) FILTER (WHERE days <= 0)               AS not_yet_due,
                       SUM(balance) FILTER (WHERE days BETWEEN 1 AND 30)   AS d1_30,
                       SUM(balance) FILTER (WHERE days BETWEEN 31 AND 60)  AS d31_60,
                       SUM(balance) FILTER (WHERE days BETWEEN 61 AND 90)  AS d61_90,
                       SUM(balance) FILTER (WHERE days > 90)               AS over_90,
                       SUM(balance)                                        AS total
                FROM open_invoices o JOIN customers c ON c.id = o.customer_id
                GROUP BY c.id, c.display_name
                ORDER BY total DESC, c.display_name""".formatted(UNPAID_STATUSES),
                new MapSqlParameterSource("org", organizationId).addValue("today", today),
                (row, n) -> new AgingRow(row.getLong("id"), row.getString("display_name"),
                        orZero(row.getBigDecimal("not_yet_due")), orZero(row.getBigDecimal("d1_30")),
                        orZero(row.getBigDecimal("d31_60")), orZero(row.getBigDecimal("d61_90")),
                        orZero(row.getBigDecimal("over_90")), row.getBigDecimal("total")));
    }

    // --- breakdowns for a period ---

    BigDecimal salesTotal(Long organizationId, LocalDate from, LocalDate to) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(subtotal), 0) FROM invoices
                WHERE organization_id = :org AND status IN %s
                  AND invoice_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)""".formatted(SALES_STATUSES),
                params(organizationId, from, to), BigDecimal.class);
    }

    List<CategoryAmount> expensesByCategory(Long organizationId, LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT ec.id, ec.name, SUM(e.amount) AS amount
                FROM expenses e JOIN expense_categories ec ON ec.id = e.category_id
                WHERE e.organization_id = :org AND e.expense_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                GROUP BY ec.id, ec.name
                ORDER BY amount DESC, ec.name""", params(organizationId, from, to),
                (row, n) -> new CategoryAmount(row.getLong("id"), row.getString("name"), row.getBigDecimal("amount")));
    }

    List<CustomerSales> salesByCustomer(Long organizationId, LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT c.id, c.display_name, COUNT(*) AS invoices, SUM(i.subtotal) AS sales,
                       SUM(i.cgst_amount + i.sgst_amount + i.igst_amount) AS tax, SUM(i.total) AS total
                FROM invoices i JOIN customers c ON c.id = i.customer_id
                WHERE i.organization_id = :org AND i.status IN %s
                  AND i.invoice_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                GROUP BY c.id, c.display_name
                ORDER BY sales DESC, c.display_name""".formatted(SALES_STATUSES), params(organizationId, from, to),
                (row, n) -> new CustomerSales(row.getLong("id"), row.getString("display_name"), row.getLong("invoices"),
                        row.getBigDecimal("sales"), row.getBigDecimal("tax"), row.getBigDecimal("total")));
    }

    /**
     * Lines with an item are grouped by the item (its current name); one-off lines, typed
     * straight onto an invoice, are grouped by their name, ignoring case.
     */
    List<ItemSales> salesByItem(Long organizationId, LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT li.item_id, COALESCE(MAX(it.name), MIN(li.name)) AS name,
                       SUM(li.quantity) AS quantity, SUM(li.amount) AS sales
                FROM invoice_items li
                JOIN invoices i ON i.id = li.invoice_id
                LEFT JOIN items it ON it.id = li.item_id
                WHERE i.organization_id = :org AND i.status IN %s
                  AND i.invoice_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                GROUP BY li.item_id, CASE WHEN li.item_id IS NULL THEN lower(li.name) END
                ORDER BY sales DESC, name""".formatted(SALES_STATUSES), params(organizationId, from, to),
                (row, n) -> new ItemSales(row.getObject("item_id", Long.class), row.getString("name"),
                        row.getBigDecimal("quantity"), row.getBigDecimal("sales")));
    }

    /** An empty bucket's SUM is NULL in SQL; send it as 0.00, like every other amount. */
    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
