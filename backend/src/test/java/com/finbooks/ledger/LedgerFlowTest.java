package com.finbooks.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.payment.PaymentMode;
import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerRepository;
import com.finbooks.customer.CustomerType;
import com.finbooks.expense.ExpenseCategoryRequest;
import com.finbooks.expense.ExpenseCategoryService;
import com.finbooks.expense.ExpenseRequest;
import com.finbooks.expense.ExpenseService;
import com.finbooks.invoice.InvoiceLineRequest;
import com.finbooks.invoice.InvoiceRequest;
import com.finbooks.invoice.InvoiceService;
import com.finbooks.ledger.LedgerModels.AccountBalance;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationRepository;
import com.finbooks.payment.PaymentAllocationRequest;
import com.finbooks.payment.PaymentRequest;
import com.finbooks.payment.PaymentService;
import com.finbooks.reports.ReportService;
import com.finbooks.user.CurrentUserProvider;

/**
 * The posting rules, end to end: real services, a real database, real commits. Each test
 * checks the exact lines an event writes, and that the books still balance after it.
 * The organization is made like sign-up makes one (default accounts and categories).
 */
@SpringBootTest
class LedgerFlowTest {

    private static final LocalDate DEC_1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate DEC_5 = LocalDate.of(2026, 12, 5);

    @Autowired private InvoiceService invoiceService;
    @Autowired private PaymentService paymentService;
    @Autowired private ExpenseService expenseService;
    @Autowired private ExpenseCategoryService categoryService;
    @Autowired private LedgerService ledgerService;
    @Autowired private LedgerReadService ledgerReadService;
    @Autowired private ReportService reportService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    @MockitoBean private CurrentOrganizationProvider currentOrganizationProvider;
    @MockitoBean private CurrentUserProvider currentUserProvider;

    private Long orgId;
    private Long customerId;
    private Long rentCategoryId;

    @BeforeEach
    void setUp() {
        // These tests call services directly with no logged-in user: audit rows get none.
        when(currentUserProvider.getCurrentUserId()).thenReturn(null);
        // With a GSTIN in Karnataka (29), a customer in Karnataka pays CGST + SGST.
        Organization organization = organizationRepository.save(
                new Organization("Ledger Test Org", "29AAACB1234M1Z2", "29", "INR"));
        orgId = organization.getId();
        when(currentOrganizationProvider.getCurrentOrganizationId()).thenReturn(orgId);
        inTransaction(() -> {
            ledgerService.createDefaultAccounts(organization);
            categoryService.createDefaultCategories(organizationRepository.getReferenceById(orgId));
        });
        rentCategoryId = jdbc.queryForObject("SELECT id FROM expense_categories WHERE organization_id = ? AND name = 'Rent'",
                Long.class, orgId);

        Customer customer = new Customer(organizationRepository.getReferenceById(orgId));
        customer.setCustomerType(CustomerType.BUSINESS);
        customer.setDisplayName("Ledger Customer");
        customer.setStateCode("29");
        customerId = customerRepository.save(customer).getId();
    }

    @AfterEach
    void cleanUp() {
        jdbc.queryForObject("SELECT purge_organization_ledger(?)", Object.class, orgId);
        jdbc.update("DELETE FROM payments WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM expenses WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM expense_categories WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM invoices WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM invoice_number_sequences WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM customers WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM organizations WHERE id = ?", orgId);
    }

    private void inTransaction(Runnable work) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    }

    /** An issued invoice: 1000.00 + 18% GST = 1180.00 (CGST 90 + SGST 90). */
    private Long issuedInvoice() {
        InvoiceLineRequest line = new InvoiceLineRequest(null, "Consulting", null, null, null, BigDecimal.ONE,
                new BigDecimal("1000.00"), new BigDecimal("18.00"));
        Long id = invoiceService.createInvoice(new InvoiceRequest(customerId, DEC_1, null, null, null, List.of(line))).id();
        invoiceService.issueInvoice(id);
        return id;
    }

    private Long payment(Long invoiceId, String amount, PaymentMode mode) {
        BigDecimal value = new BigDecimal(amount);
        return paymentService.recordPayment(new PaymentRequest(customerId, DEC_5, value, mode, null, null,
                List.of(new PaymentAllocationRequest(invoiceId, value)))).id();
    }

    private Long expense(String amount, PaymentMode mode, String notes) {
        return expenseService.createExpense(new ExpenseRequest(DEC_5, rentCategoryId, null, "December rent",
                new BigDecimal(amount), BigDecimal.ZERO, mode, null, notes)).id();
    }

    /** The lines of every entry of a record, as "KIND code Dr|Cr amount", oldest entry first. */
    private List<String> linesOf(Long sourceId, String... kinds) {
        return jdbc.queryForList("""
                SELECT e.kind || ' ' || a.code || CASE WHEN l.debit > 0 THEN ' Dr ' || l.debit ELSE ' Cr ' || l.credit END
                FROM journal_entries e JOIN journal_lines l ON l.journal_entry_id = e.id
                JOIN accounts a ON a.id = l.account_id
                WHERE e.organization_id = ? AND e.source_id = ? AND e.kind = ANY (?)
                ORDER BY e.id, l.line_number""", String.class, orgId, sourceId, kinds);
    }

    private BigDecimal balance(SystemAccount key) {
        return ledgerReadService.accounts(null).accounts().stream()
                .filter(a -> a.systemKey() == key).findFirst().orElseThrow().balance();
    }

    private void assertBooksBalance() {
        var trialBalance = ledgerReadService.trialBalance(null);
        assertThat(trialBalance.totalDebit()).isEqualByComparingTo(trialBalance.totalCredit());
    }

    @Test
    void signUpChartHasTheSystemAccountsAndOneAccountPerCategory() {
        List<AccountBalance> accounts = ledgerReadService.accounts(null).accounts();
        assertThat(accounts).filteredOn(a -> a.systemKey() != null).hasSize(SystemAccount.values().length);
        assertThat(accounts).filteredOn(a -> a.type() == AccountType.EXPENSE).extracting(AccountBalance::code)
                .startsWith("5000", "5010")
                .hasSize(ExpenseCategoryService.DEFAULT_CATEGORY_NAMES.size());
        assertThat(accounts).allSatisfy(a -> assertThat(a.balance()).isEqualByComparingTo("0"));
    }

    @Test
    void issuingAnInvoicePostsTheSaleAndTheGstOwed_andVoidingReversesIt() {
        Long invoiceId = issuedInvoice();
        assertThat(linesOf(invoiceId, "INVOICE_ISSUED")).containsExactly(
                "INVOICE_ISSUED 1100 Dr 1180.00",   // the customer owes the total
                "INVOICE_ISSUED 4000 Cr 1000.00",   // sales, before GST
                "INVOICE_ISSUED 2100 Cr 90.00",     // output CGST owed to the government
                "INVOICE_ISSUED 2110 Cr 90.00");    // output SGST (no IGST line: it is zero)
        assertThat(balance(SystemAccount.RECEIVABLE)).isEqualByComparingTo("1180.00");

        invoiceService.voidInvoice(invoiceId);
        assertThat(linesOf(invoiceId, "INVOICE_VOIDED")).containsExactly(
                "INVOICE_VOIDED 1100 Cr 1180.00", "INVOICE_VOIDED 4000 Dr 1000.00",
                "INVOICE_VOIDED 2100 Dr 90.00", "INVOICE_VOIDED 2110 Dr 90.00");
        Integer voidDated = jdbc.queryForObject("SELECT count(*) FROM journal_entries WHERE source_id = ? AND kind = "
                + "'INVOICE_VOIDED' AND entry_date = ?", Integer.class, invoiceId, DEC_1);
        assertThat(voidDated).isEqualTo(1);                 // dated like the entry it reverses
        assertThat(balance(SystemAccount.RECEIVABLE)).isEqualByComparingTo("0");
        assertThat(balance(SystemAccount.SALES)).isEqualByComparingTo("0");
        assertBooksBalance();
    }

    @Test
    void aPaymentMovesMoneyFromReceivableToBankOrCash_andDeletingItReversesIt() {
        Long invoiceId = issuedInvoice();
        Long upi = payment(invoiceId, "1000.00", PaymentMode.UPI);
        Long cash = payment(invoiceId, "180.00", PaymentMode.CASH);
        assertThat(linesOf(upi, "PAYMENT_RECEIVED")).containsExactly(
                "PAYMENT_RECEIVED 1010 Dr 1000.00", "PAYMENT_RECEIVED 1100 Cr 1000.00");
        assertThat(linesOf(cash, "PAYMENT_RECEIVED")).containsExactly(
                "PAYMENT_RECEIVED 1000 Dr 180.00", "PAYMENT_RECEIVED 1100 Cr 180.00");
        assertThat(balance(SystemAccount.RECEIVABLE)).isEqualByComparingTo("0");

        paymentService.deletePayment(upi);
        assertThat(linesOf(upi, "PAYMENT_DELETED")).containsExactly(
                "PAYMENT_DELETED 1010 Cr 1000.00", "PAYMENT_DELETED 1100 Dr 1000.00");
        assertThat(balance(SystemAccount.BANK)).isEqualByComparingTo("0");
        assertThat(balance(SystemAccount.RECEIVABLE)).isEqualByComparingTo("1000.00");
        assertBooksBalance();
    }

    @Test
    void expensesPostToTheirCategory_editsRepostOnlyWhenFiguresChange_deletesReverse() {
        Long expenseId = expense("5000.00", PaymentMode.BANK_TRANSFER, null);
        assertThat(linesOf(expenseId, "EXPENSE_RECORDED")).containsExactly(
                "EXPENSE_RECORDED 5000 Dr 5000.00", "EXPENSE_RECORDED 1010 Cr 5000.00");

        // Only the notes change: no new entries.
        expenseService.updateExpense(expenseId, new ExpenseRequest(DEC_5, rentCategoryId, null, "December rent",
                new BigDecimal("5000.00"), BigDecimal.ZERO, PaymentMode.BANK_TRANSFER, null, "Paid on time"));
        assertThat(linesOf(expenseId, "EXPENSE_RECORDED", "EXPENSE_REVERSED")).hasSize(2);

        // The amount and the mode change: the old entry is reversed, a new one posted.
        expenseService.updateExpense(expenseId, new ExpenseRequest(DEC_5, rentCategoryId, null, "December rent",
                new BigDecimal("5500.00"), BigDecimal.ZERO, PaymentMode.CASH, null, null));
        assertThat(linesOf(expenseId, "EXPENSE_RECORDED", "EXPENSE_REVERSED")).containsExactly(
                "EXPENSE_RECORDED 5000 Dr 5000.00", "EXPENSE_RECORDED 1010 Cr 5000.00",
                "EXPENSE_REVERSED 5000 Cr 5000.00", "EXPENSE_REVERSED 1010 Dr 5000.00",
                "EXPENSE_RECORDED 5000 Dr 5500.00", "EXPENSE_RECORDED 1000 Cr 5500.00");

        expenseService.deleteExpense(expenseId);
        assertThat(balance(SystemAccount.CASH)).isEqualByComparingTo("0");
        assertThat(balance(SystemAccount.BANK)).isEqualByComparingTo("0");
        assertBooksBalance();
    }

    @Test
    void afterAMixOfEventsTheLedgerAgreesWithTheInvoicesAndTheProfitReport() {
        Long paid = issuedInvoice();
        Long partlyPaid = issuedInvoice();
        Long voided = issuedInvoice();
        payment(paid, "1180.00", PaymentMode.UPI);
        payment(partlyPaid, "500.00", PaymentMode.CASH);
        invoiceService.voidInvoice(voided);
        expense("2000.00", PaymentMode.CASH, null);

        assertBooksBalance();
        BigDecimal unpaid = jdbc.queryForObject("SELECT SUM(total - amount_paid) FROM invoices WHERE organization_id = ?"
                + " AND status IN ('ISSUED', 'PARTIALLY_PAID')", BigDecimal.class, orgId);
        assertThat(balance(SystemAccount.RECEIVABLE)).isEqualByComparingTo(unpaid).isEqualByComparingTo("680.00");
        assertThat(balance(SystemAccount.CASH)).isEqualByComparingTo("-1500.00");   // 500 in, 2000 out
        assertThat(balance(SystemAccount.OUTPUT_CGST)).isEqualByComparingTo("180.00");

        // The profit and loss (from the ledger) and Phase 8's sales report (from invoices) agree.
        var report = ledgerReadService.profitAndLoss(DEC_1, DEC_5);
        assertThat(report.totalIncome()).isEqualByComparingTo(reportService.salesByCustomer(DEC_1, DEC_5).totals().sales())
                .isEqualByComparingTo("2000.00");
        assertThat(report.totalExpenses()).isEqualByComparingTo("2000.00");
        assertThat(report.profit()).isEqualByComparingTo("0.00");
    }

    @Test
    void accountLedgerShowsOpeningBalanceAndARunningBalance() {
        Long invoiceId = issuedInvoice();                   // 1 Dec: owes 1180
        payment(invoiceId, "400.00", PaymentMode.UPI);       // 5 Dec: owes 780
        Long receivable = jdbc.queryForObject("SELECT id FROM accounts WHERE organization_id = ? AND system_key = "
                + "'RECEIVABLE'", Long.class, orgId);

        var ledger = ledgerReadService.accountLedger(receivable, DEC_5, DEC_5, 0, 100);
        assertThat(ledger.openingBalance()).isEqualByComparingTo("1180.00");
        assertThat(ledger.lines()).singleElement().satisfies(line -> {
            assertThat(line.credit()).isEqualByComparingTo("400.00");
            assertThat(line.balance()).isEqualByComparingTo("780.00");
            assertThat(line.kind()).isEqualTo(EntryKind.PAYMENT_RECEIVED);
        });
        assertThat(ledger.closingBalance()).isEqualByComparingTo("780.00");
    }

    @Test
    void accountLedgerPagesKeepTheRunningBalanceAndThePeriodTotals() {
        Long invoiceId = issuedInvoice();                   // 1 Dec: owes 1180
        payment(invoiceId, "100.00", PaymentMode.UPI);       // 5 Dec: 1080
        payment(invoiceId, "200.00", PaymentMode.UPI);       // 5 Dec: 880
        payment(invoiceId, "300.00", PaymentMode.UPI);       // 5 Dec: 580
        Long receivable = jdbc.queryForObject("SELECT id FROM accounts WHERE organization_id = ? AND system_key = "
                + "'RECEIVABLE'", Long.class, orgId);

        var first = ledgerReadService.accountLedger(receivable, DEC_1, DEC_5, 0, 2);
        assertThat(first.totalLines()).isEqualTo(4);
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(first.pageOpeningBalance()).isEqualByComparingTo("0.00");
        assertThat(first.lines()).extracting(line -> line.balance().toPlainString()).containsExactly("1180.00", "1080.00");

        var second = ledgerReadService.accountLedger(receivable, DEC_1, DEC_5, 1, 2);
        assertThat(second.pageOpeningBalance()).isEqualByComparingTo("1080.00");   // brought forward
        assertThat(second.lines()).extracting(line -> line.balance().toPlainString()).containsExactly("880.00", "580.00");
        // The period's figures are the same on every page, not just the page's own lines.
        assertThat(second.openingBalance()).isEqualByComparingTo("0.00");
        assertThat(second.closingBalance()).isEqualByComparingTo("580.00");
        assertThat(second.account().debits()).isEqualByComparingTo("1180.00");
        assertThat(second.account().credits()).isEqualByComparingTo("600.00");

        var past = ledgerReadService.accountLedger(receivable, DEC_1, DEC_5, 5, 2);
        assertThat(past.lines()).isEmpty();
        assertThat(past.pageOpeningBalance()).isEqualByComparingTo("580.00");

        assertThatThrownBy(() -> ledgerReadService.accountLedger(receivable, DEC_1, DEC_5, 0, 501))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ledgerReadService.accountLedger(receivable, DEC_1, DEC_5, -1, 10))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void categoryAccountsFollowTheirCategory() {
        Long travelId = categoryService.createCategory(new ExpenseCategoryRequest("Conference fees")).id();
        String code = jdbc.queryForObject("SELECT code FROM accounts WHERE expense_category_id = ?", String.class, travelId);
        int last = 5000 + 10 * (ExpenseCategoryService.DEFAULT_CATEGORY_NAMES.size() - 1);
        assertThat(code).isEqualTo(String.valueOf(last + 10));

        categoryService.renameCategory(travelId, new ExpenseCategoryRequest("Conferences"));
        assertThat(jdbc.queryForObject("SELECT name FROM accounts WHERE expense_category_id = ?", String.class, travelId))
                .isEqualTo("Conferences");

        categoryService.deleteCategory(travelId);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts WHERE expense_category_id = ?", Integer.class,
                travelId)).isZero();
    }

    @Test
    void theDatabaseRefusesUnbalancedChangedOrDeletedEntries() {
        Long cash = jdbc.queryForObject("SELECT id FROM accounts WHERE organization_id = ? AND system_key = 'CASH'",
                Long.class, orgId);
        Long sales = jdbc.queryForObject("SELECT id FROM accounts WHERE organization_id = ? AND system_key = 'SALES'",
                Long.class, orgId);

        // Unbalanced: refused at commit by the deferred trigger.
        assertThatThrownBy(() -> inTransaction(() -> {
            Long entry = jdbc.queryForObject("INSERT INTO journal_entries (organization_id, entry_date, kind, description)"
                    + " VALUES (?, ?, 'MANUAL', 'Unbalanced') RETURNING id", Long.class, orgId, DEC_1);
            jdbc.update("INSERT INTO journal_lines (journal_entry_id, organization_id, line_number, account_id, debit)"
                    + " VALUES (?, ?, 1, ?, 100)", entry, orgId, cash);
            jdbc.update("INSERT INTO journal_lines (journal_entry_id, organization_id, line_number, account_id, credit)"
                    + " VALUES (?, ?, 2, ?, 99)", entry, orgId, sales);
        })).hasMessageContaining("does not balance");

        // A posted entry cannot be changed or deleted.
        Long invoiceId = issuedInvoice();
        assertThatThrownBy(() -> jdbc.update("UPDATE journal_lines SET debit = debit + 1 WHERE organization_id = ?"
                + " AND debit > 0", orgId)).hasMessageContaining("cannot be changed");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM journal_entries WHERE organization_id = ? AND source_id = ?",
                orgId, invoiceId)).hasMessageContaining("cannot be changed");

        // A line cannot use another organization's account.
        Long otherCash = jdbc.queryForObject("SELECT id FROM accounts WHERE organization_id <> ? AND system_key = 'CASH'"
                + " LIMIT 1", Long.class, orgId);
        if (otherCash != null) {
            Long entry = jdbc.queryForObject("SELECT id FROM journal_entries WHERE organization_id = ? LIMIT 1",
                    Long.class, orgId);
            assertThatThrownBy(() -> jdbc.update("INSERT INTO journal_lines (journal_entry_id, organization_id,"
                    + " line_number, account_id, debit) VALUES (?, ?, 99, ?, 1)", entry, orgId, otherCash))
                    .hasMessageContaining("fk_journal_lines_account");
        }
    }
}
