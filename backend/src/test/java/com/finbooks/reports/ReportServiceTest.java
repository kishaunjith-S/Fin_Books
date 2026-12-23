package com.finbooks.reports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.reports.ReportModels.AgingRow;
import com.finbooks.reports.ReportModels.CustomerSales;
import com.finbooks.reports.ReportModels.DashboardResponse;
import com.finbooks.reports.ReportModels.GstMonth;
import com.finbooks.reports.ReportModels.MonthlyFigures;
import com.finbooks.user.CurrentUserProvider;

/**
 * Every report checked to the paisa against a small, known set of records in a real
 * PostgreSQL database (the SQL is what is being tested). Each figure below was worked out
 * by hand from the records in setUp().
 *
 * "Now" is 01:00 on 15 January 2027 in India, which is still 14 January in UTC: reports
 * using the wrong time zone would put invoice 10 (due 14 Jan) as due today, not overdue.
 */
@SpringBootTest
class ReportServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 1, 15);
    private static final String GSTIN = "29AAACB1234M1Z2";

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2027-01-14T19:30:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    private ReportService reportService;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private CurrentOrganizationProvider currentOrganizationProvider;

    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    private long org;
    private long otherOrg;
    private int invoiceNumber;

    private long insertOrganization(String name) {
        return jdbc.queryForObject("INSERT INTO organizations (name, state_code) VALUES (?, '29') RETURNING id",
                Long.class, name);
    }

    private long insertCustomer(long organizationId, String name) {
        return jdbc.queryForObject("""
                INSERT INTO customers (organization_id, customer_type, display_name, state_code)
                VALUES (?, 'BUSINESS', ?, '29') RETURNING id""", Long.class, organizationId, name);
    }

    /** An invoice in a given state; the total is worked out here, as the app would. */
    private long insertInvoice(long organizationId, long customerId, String status, String invoiceDate,
            String dueDate, String subtotal, String cgst, String sgst, String igst, String paid) {
        BigDecimal total = new BigDecimal(subtotal).add(new BigDecimal(cgst)).add(new BigDecimal(sgst))
                .add(new BigDecimal(igst));
        boolean draft = status.equals("DRAFT");
        return jdbc.queryForObject("""
                INSERT INTO invoices (organization_id, customer_id, invoice_number, status, invoice_date, due_date,
                    customer_name, place_of_supply, subtotal, cgst_amount, sgst_amount, igst_amount, total,
                    amount_paid, issued_at, voided_at, organization_name, organization_state_code, organization_gstin)
                VALUES (?, ?, ?, ?, CAST(? AS date), CAST(? AS date), 'Customer', '29', ?, ?, ?, ?, ?, ?,
                    ?, ?, 'Report Traders', '29', ?) RETURNING id""", Long.class,
                organizationId, customerId, draft ? null : "R-" + (++invoiceNumber), status, invoiceDate, dueDate,
                new BigDecimal(subtotal), new BigDecimal(cgst), new BigDecimal(sgst), new BigDecimal(igst), total,
                new BigDecimal(paid), draft ? null : java.sql.Timestamp.from(Instant.now()),
                status.equals("VOID") ? java.sql.Timestamp.from(Instant.now()) : null, GSTIN);
    }

    private void insertLine(long invoiceId, int lineNumber, Long itemId, String name, String quantity, String amount) {
        jdbc.update("""
                INSERT INTO invoice_items (invoice_id, line_number, item_id, name, quantity, unit_price, gst_rate, amount)
                VALUES (?, ?, ?, ?, ?, ?, 0, ?)""", invoiceId, lineNumber, itemId, name, new BigDecimal(quantity),
                new BigDecimal(amount), new BigDecimal(amount));
    }

    private void insertPayment(long organizationId, long customerId, String date, String amount) {
        jdbc.update("INSERT INTO payments (organization_id, customer_id, payment_date, amount, mode)"
                + " VALUES (?, ?, CAST(? AS date), ?, 'UPI')", organizationId, customerId, date, new BigDecimal(amount));
    }

    private long insertCategory(String name) {
        return jdbc.queryForObject("INSERT INTO expense_categories (organization_id, name) VALUES (?, ?) RETURNING id",
                Long.class, org, name);
    }

    private void insertExpense(long categoryId, Long vendorId, String date, String amount, String cgst, String sgst) {
        BigDecimal total = new BigDecimal(amount).add(new BigDecimal(cgst)).add(new BigDecimal(sgst));
        jdbc.update("""
                INSERT INTO expenses (organization_id, expense_date, category_id, vendor_id, amount, gst_rate,
                    cgst_amount, sgst_amount, total, mode)
                VALUES (?, CAST(? AS date), ?, ?, ?, 0, ?, ?, ?, 'CASH')""", org, date, categoryId, vendorId,
                new BigDecimal(amount), new BigDecimal(cgst), new BigDecimal(sgst), total);
    }

    @BeforeEach
    void setUp() {
        org = insertOrganization("Report Traders");
        otherOrg = insertOrganization("Other Traders");
        when(currentOrganizationProvider.getCurrentOrganizationId()).thenReturn(org);

        long acme = insertCustomer(org, "Acme");
        long bharat = insertCustomer(org, "Bharat");
        long widget = jdbc.queryForObject("INSERT INTO items (organization_id, item_type, name) VALUES (?, 'GOODS', 'Widget')"
                + " RETURNING id", Long.class, org);

        //                                                 invoice     due          subtotal  cgst  sgst  igst  paid
        long i1 = insertInvoice(org, acme, "ISSUED", "2027-01-01", "2027-01-31", "1000", "90", "90", "0", "0");
        long i2 = insertInvoice(org, acme, "PARTIALLY_PAID", "2026-12-01", "2026-12-16", "2000", "0", "0", "360", "360");
        long i3 = insertInvoice(org, bharat, "PAID", "2026-11-10", "2026-11-15", "500", "45", "45", "0", "590");
        insertInvoice(org, bharat, "ISSUED", "2026-10-01", "2026-12-15", "300", "0", "0", "0", "0");   // i4
        insertInvoice(org, bharat, "ISSUED", "2026-04-01", "2026-07-01", "100", "0", "0", "0", "0");   // i5: 1st day of FY
        long i6 = insertInvoice(org, acme, "DRAFT", "2027-01-05", "2027-01-05", "9999", "0", "0", "0", "0");
        insertInvoice(org, acme, "VOID", "2027-01-06", "2027-01-06", "7777", "0", "0", "0", "0");      // i7
        insertInvoice(org, acme, "ISSUED", "2026-03-31", "2026-03-31", "50", "0", "0", "0", "0");      // i8: last FY
        insertInvoice(otherOrg, insertCustomer(otherOrg, "Stranger"), "ISSUED", "2027-01-02", "2027-01-02",
                "100000", "0", "0", "0", "0");                                                          // i9: other org
        insertInvoice(org, bharat, "ISSUED", "2027-01-10", "2027-01-14", "10", "0", "0", "0", "0");    // i10: 1 day late
        insertInvoice(org, acme, "ISSUED", "2026-10-10", "2026-11-15", "20", "0", "0", "0", "0");      // i11: 61 days
        insertInvoice(org, bharat, "ISSUED", "2027-01-12", "2027-01-15", "5", "0", "0", "0", "0");     // i12: due today

        insertLine(i1, 1, widget, "Widget", "2", "1000");
        insertLine(i2, 1, null, "Consulting", "1", "2000");
        insertLine(i3, 1, null, "consulting", "1", "500");
        insertLine(i6, 1, widget, "Widget", "9", "9999");                                              // draft: not counted

        insertPayment(org, acme, "2027-01-03", "360");
        insertPayment(org, bharat, "2026-11-20", "590");
        insertPayment(org, acme, "2026-01-10", "1000");                                                // before the chart

        long rent = insertCategory("Rent");
        long travel = insertCategory("Travel");
        long vendor = jdbc.queryForObject("INSERT INTO vendors (organization_id, display_name, state_code)"
                + " VALUES (?, 'Cabs', '29') RETURNING id", Long.class, org);
        insertExpense(rent, null, "2027-01-02", "400", "0", "0");
        insertExpense(travel, vendor, "2026-12-05", "1000", "90", "90");
        insertExpense(rent, null, "2026-03-15", "5000", "0", "0");                                     // last FY
    }

    @AfterEach
    void cleanUp() {
        for (long id : List.of(org, otherOrg)) {
            jdbc.update("DELETE FROM payments WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM expenses WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM expense_categories WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM vendors WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM invoices WHERE organization_id = ?", id);  // lines go by CASCADE
            jdbc.update("DELETE FROM items WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM customers WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM organizations WHERE id = ?", id);
        }
    }

    private static BigDecimal rupees(String amount) {
        return new BigDecimal(amount).setScale(2);
    }

    @Test
    void dashboard() {
        DashboardResponse dashboard = reportService.dashboard();

        assertThat(dashboard.today()).isEqualTo(TODAY);                           // India's date, not UTC's
        assertThat(dashboard.financialYearStart()).isEqualTo(LocalDate.of(2026, 4, 1));
        // Unpaid balances, GST included: 1180 + 2000 + 300 + 100 + 50 + 10 + 20 + 5
        assertThat(dashboard.receivables()).isEqualTo(rupees("3665"));
        // Due before today: 2000 + 300 + 100 + 50 + 20 + 10 (not i1, not i12 due today)
        assertThat(dashboard.overdue()).isEqualTo(rupees("2480"));
        assertThat(dashboard.overdueCount()).isEqualTo(6);
        // January, before GST: 1000 + 10 + 5 (not the draft, the void or the other organization)
        assertThat(dashboard.salesThisMonth()).isEqualTo(rupees("1015"));
        assertThat(dashboard.receivedThisMonth()).isEqualTo(rupees("360"));
        assertThat(dashboard.expensesThisMonth()).isEqualTo(rupees("400"));
        // Since 1 April 2026: sales 3935 - expenses (400 + 1000) = 2535; i8 and the March rent are last year
        assertThat(dashboard.profitThisFinancialYear()).isEqualTo(rupees("2535"));

        List<MonthlyFigures> months = dashboard.lastTwelveMonths();
        assertThat(months).hasSize(12);
        assertThat(months.getFirst().month()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(months.getLast().month()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(months.get(1)).isEqualTo(new MonthlyFigures(LocalDate.of(2026, 3, 1), rupees("50"),
                rupees("5000"), rupees("0")));
        assertThat(months.get(10)).isEqualTo(new MonthlyFigures(LocalDate.of(2026, 12, 1), rupees("2000"),
                rupees("1000"), rupees("0")));
        assertThat(months.getFirst().received()).isEqualTo(rupees("0"));         // the Jan 2026 payment is outside

        // Most overdue first; i10 (1 day late) is the sixth, so not shown.
        assertThat(dashboard.overdueInvoices()).extracting(o -> o.dueDate().toString())
                .containsExactly("2026-03-31", "2026-07-01", "2026-11-15", "2026-12-15", "2026-12-16");
        assertThat(dashboard.overdueInvoices().getLast().daysOverdue()).isEqualTo(30);
        assertThat(dashboard.overdueInvoices().getLast().balanceDue()).isEqualTo(rupees("2000"));
        assertThat(dashboard.recentPayments()).extracting(p -> p.paymentDate().toString())
                .containsExactly("2027-01-03", "2026-11-20", "2026-01-10");
    }

    @Test
    void profitAndLossCountsIssuedInvoicesBeforeGstWithBothEndsOfThePeriodIncluded() {
        var year = reportService.profitAndLoss(LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31));
        assertThat(year.sales()).isEqualTo(rupees("3935"));
        assertThat(year.expenses()).extracting(e -> e.name() + " " + e.amount())
                .containsExactly("Travel 1000.00", "Rent 400.00");
        assertThat(year.totalExpenses()).isEqualTo(rupees("1400"));
        assertThat(year.profit()).isEqualTo(rupees("2535"));

        assertThat(reportService.profitAndLoss(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 1)).sales())
                .isEqualTo(rupees("100"));
        assertThat(reportService.profitAndLoss(LocalDate.of(2026, 3, 31), LocalDate.of(2026, 3, 31)).sales())
                .isEqualTo(rupees("50"));
    }

    @Test
    void emptyPeriodGivesZerosNotErrors() {
        var empty = reportService.profitAndLoss(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 31));
        assertThat(empty.sales()).isEqualTo(rupees("0"));
        assertThat(empty.expenses()).isEmpty();
        assertThat(empty.profit()).isEqualTo(rupees("0"));
        assertThat(reportService.salesByCustomer(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 31)).totals().sales())
                .isEqualTo(rupees("0"));
    }

    @Test
    void agingPutsEachBalanceInTheRightBucket() {
        var aging = reportService.receivablesAging();

        // Acme: i1 not yet due 1180, i2 30 days late 2000, i11 61 days late 20, i8 290 days late 50
        assertThat(aging.customers().getFirst()).isEqualTo(new AgingRow(aging.customers().getFirst().customerId(),
                "Acme", rupees("1180"), rupees("2000"), rupees("0"), rupees("20"), rupees("50"), rupees("3250")));
        // Bharat: i12 due today 5, i10 1 day 10, i4 31 days 300, i5 198 days 100 (i3 is paid)
        assertThat(aging.customers().get(1)).isEqualTo(new AgingRow(aging.customers().get(1).customerId(),
                "Bharat", rupees("5"), rupees("10"), rupees("300"), rupees("0"), rupees("100"), rupees("415")));
        assertThat(aging.totals()).isEqualTo(new AgingRow(null, null, rupees("1185"), rupees("2010"), rupees("300"),
                rupees("20"), rupees("150"), rupees("3665")));
    }

    @Test
    void salesByCustomerAndByItem() {
        LocalDate from = LocalDate.of(2026, 4, 1);
        LocalDate to = LocalDate.of(2027, 3, 31);

        var byCustomer = reportService.salesByCustomer(from, to);
        assertThat(byCustomer.customers()).extracting(CustomerSales::customerName, CustomerSales::invoiceCount,
                CustomerSales::sales, CustomerSales::tax, CustomerSales::total).containsExactly(
                        tuple("Acme", 3L, rupees("3020"), rupees("540"), rupees("3560")),
                        tuple("Bharat", 5L, rupees("915"), rupees("90"), rupees("1005")));
        assertThat(byCustomer.totals().sales()).isEqualTo(rupees("3935"));
        assertThat(byCustomer.totals().total()).isEqualTo(rupees("4565"));

        // One-off "Consulting" and "consulting" lines are one row; the draft's Widget line is not counted.
        var byItem = reportService.salesByItem(from, to);
        assertThat(byItem.items()).hasSize(2);
        assertThat(byItem.items().getFirst().name()).isEqualToIgnoringCase("Consulting");
        assertThat(byItem.items().getFirst().sales()).isEqualByComparingTo("2500");
        assertThat(byItem.items().getFirst().itemId()).isNull();
        assertThat(byItem.items().get(1).name()).isEqualTo("Widget");
        assertThat(byItem.items().get(1).quantity()).isEqualByComparingTo("2");
        assertThat(byItem.totalSales()).isEqualTo(rupees("3500"));
    }

    @Test
    void gstSummaryNetsTaxChargedAgainstTaxPaidMonthByMonth() {
        var gst = reportService.gstSummary(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 31));

        assertThat(gst.months()).extracting(GstMonth::month)
                .containsExactly(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1));
        // December: IGST 360 charged (i2); CGST + SGST 180 paid on the taxi (expense 2)
        GstMonth december = gst.months().getFirst();
        assertThat(december.outputIgst()).isEqualTo(rupees("360"));
        assertThat(december.inputTotal()).isEqualTo(rupees("180"));
        assertThat(december.net()).isEqualTo(rupees("180"));
        // January: CGST + SGST 180 charged (i1), nothing paid
        assertThat(gst.months().get(1).outputCgst()).isEqualTo(rupees("90"));
        assertThat(gst.months().get(1).net()).isEqualTo(rupees("180"));
        assertThat(gst.totals().outputTotal()).isEqualTo(rupees("540"));
        assertThat(gst.totals().net()).isEqualTo(rupees("360"));
    }

    @Test
    void periodsAreChecked() {
        assertThatThrownBy(() -> reportService.profitAndLoss(LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 1)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> reportService.gstSummary(LocalDate.of(2020, 1, 1), LocalDate.of(2026, 1, 1)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("5 years");
    }

    @Test
    void financialYearStartsInApril() {
        assertThat(ReportService.financialYearStart(LocalDate.of(2027, 3, 31))).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(ReportService.financialYearStart(LocalDate.of(2027, 4, 1))).isEqualTo(LocalDate.of(2027, 4, 1));
    }
}
