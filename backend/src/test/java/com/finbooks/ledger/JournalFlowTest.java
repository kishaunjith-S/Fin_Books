package com.finbooks.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.payment.PaymentMode;
import com.finbooks.common.time.IndianDates;
import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerRepository;
import com.finbooks.customer.CustomerType;
import com.finbooks.expense.ExpenseCategoryService;
import com.finbooks.expense.ExpenseRequest;
import com.finbooks.expense.ExpenseService;
import com.finbooks.invoice.InvoiceLineRequest;
import com.finbooks.invoice.InvoiceRequest;
import com.finbooks.invoice.InvoiceService;
import com.finbooks.ledger.AccountRequests.CreateAccountRequest;
import com.finbooks.ledger.AccountRequests.UpdateAccountRequest;
import com.finbooks.ledger.JournalModels.CreateJournalRequest;
import com.finbooks.ledger.JournalModels.JournalLineRequest;
import com.finbooks.ledger.LedgerModels.AccountAmount;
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
 * Phase 9b end to end: accounts the organization adds, manual journals and their reversal,
 * and the profit and loss and balance sheet read from the ledger. Real services, a real
 * database, real commits; the organization is made like sign-up makes one.
 */
@SpringBootTest
class JournalFlowTest {

    @Autowired private JournalService journalService;
    @Autowired private AccountService accountService;
    @Autowired private LedgerService ledgerService;
    @Autowired private LedgerReadService ledgerReadService;
    @Autowired private InvoiceService invoiceService;
    @Autowired private PaymentService paymentService;
    @Autowired private ExpenseService expenseService;
    @Autowired private ExpenseCategoryService categoryService;
    @Autowired private ReportService reportService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private Clock clock;

    @MockitoBean private CurrentOrganizationProvider currentOrganizationProvider;
    @MockitoBean private CurrentUserProvider currentUserProvider;

    private Long orgId;
    private Long otherOrgId;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        // These tests call services directly with no logged-in user: audit rows get none.
        when(currentUserProvider.getCurrentUserId()).thenReturn(null);
        today = IndianDates.today(clock);
        otherOrgId = newOrganization("Journal Other Org", null);
        orgId = newOrganization("Journal Test Org", "29AAACB1234M1Z2");
        when(currentOrganizationProvider.getCurrentOrganizationId()).thenReturn(orgId);
    }

    private Long newOrganization(String name, String gstin) {
        Organization organization = organizationRepository.save(new Organization(name, gstin, "29", "INR"));
        when(currentOrganizationProvider.getCurrentOrganizationId()).thenReturn(organization.getId());
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            ledgerService.createDefaultAccounts(organization);
            categoryService.createDefaultCategories(organizationRepository.getReferenceById(organization.getId()));
        });
        return organization.getId();
    }

    @AfterEach
    void cleanUp() {
        for (Long org : java.util.stream.Stream.of(orgId, otherOrgId).filter(java.util.Objects::nonNull).toList()) {
            jdbc.queryForObject("SELECT purge_organization_ledger(?)", Object.class, org);
            jdbc.update("DELETE FROM payments WHERE organization_id = ?", org);
            jdbc.update("DELETE FROM expenses WHERE organization_id = ?", org);
            jdbc.update("DELETE FROM expense_categories WHERE organization_id = ?", org);
            jdbc.update("DELETE FROM invoices WHERE organization_id = ?", org);
            jdbc.update("DELETE FROM invoice_number_sequences WHERE organization_id = ?", org);
            jdbc.update("DELETE FROM customers WHERE organization_id = ?", org);
            jdbc.update("DELETE FROM organizations WHERE id = ?", org);
        }
    }

    // --- helpers ---

    private Long account(Long org, String code) {
        return jdbc.queryForObject("SELECT id FROM accounts WHERE organization_id = ? AND code = ?", Long.class, org, code);
    }

    private Long account(String code) {
        return account(orgId, code);
    }

    private static JournalLineRequest dr(Long accountId, String amount) {
        return new JournalLineRequest(accountId, new BigDecimal(amount), null);
    }

    private static JournalLineRequest cr(Long accountId, String amount) {
        return new JournalLineRequest(accountId, null, new BigDecimal(amount));
    }

    private Long journal(LocalDate date, String description, JournalLineRequest... lines) {
        return journalService.createJournal(new CreateJournalRequest(date, description, List.of(lines))).id();
    }

    /** Opening balances: 50,000 in the bank and 5,000 cash, put in by the owner. */
    private Long openingBalances() {
        return journal(today, "Opening balances", dr(account("1010"), "50000.00"), dr(account("1000"), "5000.00"),
                cr(account("3000"), "55000.00"));
    }

    private long entryCount() {
        return jdbc.queryForObject("SELECT count(*) FROM journal_entries WHERE organization_id = ?", Long.class, orgId);
    }

    private BigDecimal balance(String code) {
        return ledgerReadService.accounts(null).accounts().stream()
                .filter(a -> a.code().equals(code)).findFirst().orElseThrow().balance();
    }

    private static List<String> rows(List<AccountAmount> amounts) {
        return amounts.stream().map(a -> a.code() + " " + a.amount()).toList();
    }

    // --- manual journals ---

    @Test
    void aManualJournalPostsItsLinesAsWritten() {
        Long id = openingBalances();

        var journal = journalService.getJournal(id);
        assertThat(journal.kind()).isEqualTo(EntryKind.MANUAL);
        assertThat(journal.sourceId()).isNull();
        assertThat(journal.lines()).extracting(l -> l.accountCode() + " " + l.debit() + " " + l.credit())
                .containsExactly("1010 50000.00 0.00", "1000 5000.00 0.00", "3000 0.00 55000.00");
        assertThat(journal.totalDebit()).isEqualByComparingTo(journal.totalCredit()).isEqualByComparingTo("55000");
        assertThat(balance("1010")).isEqualByComparingTo("50000.00");
        assertThat(balance("3000")).isEqualByComparingTo("55000.00");   // equity: credit-normal, so positive
    }

    @Test
    void aJournalThatIsWrongInAnyWayIsRefusedAndPostsNothing() {
        Long bank = account("1010");
        Long capital = account("3000");
        Long otherOrgsCash = account(otherOrgId, "1000");

        assertThatThrownBy(() -> journal(today, "Unbalanced", dr(bank, "100.00"), cr(capital, "90.00")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("must be equal");
        assertThatThrownBy(() -> journal(today, "Both sides", new JournalLineRequest(bank, BigDecimal.TEN, BigDecimal.TEN),
                cr(capital, "0.00")))
                .isInstanceOf(BadRequestException.class).hasMessage("Line 1: enter either a debit or a credit");
        assertThatThrownBy(() -> journal(today, "Empty line", dr(bank, "100.00"), new JournalLineRequest(capital, null,
                null)))
                .isInstanceOf(BadRequestException.class).hasMessage("Line 2: enter either a debit or a credit");
        assertThatThrownBy(() -> journal(today, "Receivable", dr(account("1100"), "100.00"), cr(capital, "100.00")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Accounts receivable");
        assertThatThrownBy(() -> journal(today, "Other org", dr(otherOrgsCash, "100.00"), cr(capital, "100.00")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Line 1: account " + otherOrgsCash);

        assertThat(entryCount()).isZero();
    }

    @Test
    void reversingAJournalCancelsItOnTheSameDate_onceOnly() {
        LocalDate lastMonth = today.minusMonths(1);
        Long id = journal(lastMonth, "Owner's loan", dr(account("1010"), "2500.00"), cr(account("3000"), "2500.00"));

        var reversal = journalService.reverseJournal(id);
        assertThat(reversal.kind()).isEqualTo(EntryKind.MANUAL_REVERSED);
        assertThat(reversal.date()).isEqualTo(lastMonth);
        assertThat(reversal.reversesEntryId()).isEqualTo(id);
        assertThat(reversal.description()).isEqualTo("Reversed: Owner's loan");
        assertThat(reversal.lines()).extracting(l -> l.accountCode() + " " + l.debit() + " " + l.credit())
                .containsExactly("1010 0.00 2500.00", "3000 2500.00 0.00");
        assertThat(balance("1010")).isEqualByComparingTo("0");
        assertThat(journalService.getJournal(id).reversedByEntryId()).isEqualTo(reversal.id());

        assertThatThrownBy(() -> journalService.reverseJournal(id)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> journalService.reverseJournal(reversal.id()))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("itself a reversal");

        var list = journalService.listJournals(PageRequest.of(0, 20));
        assertThat(list.content()).extracting(j -> j.kind() + " " + j.total() + " " + j.reversedByEntryId())
                .containsExactly("MANUAL_REVERSED 2500.00 null", "MANUAL 2500.00 " + reversal.id());
    }

    @Test
    void onlyManualJournalsAreReversedHere_andOtherOrganizationsEntriesAreNotFound() {
        Long invoiceEntry = issuedInvoiceEntry(today);
        assertThatThrownBy(() -> journalService.reverseJournal(invoiceEntry))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("void or delete that instead");
        assertThat(journalService.getJournal(invoiceEntry).kind()).isEqualTo(EntryKind.INVOICE_ISSUED);
        assertThat(journalService.listJournals(PageRequest.of(0, 20)).content()).isEmpty();   // manual only

        when(currentOrganizationProvider.getCurrentOrganizationId()).thenReturn(otherOrgId);
        assertThatThrownBy(() -> journalService.getJournal(invoiceEntry)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> journalService.reverseJournal(invoiceEntry))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // --- accounts ---

    @Test
    void anAddedAccountCanBeRenamedAndDeactivated_andAnInactiveOneIsNotUsedInNewJournals() {
        AccountBalance loan = accountService.createAccount(
                new CreateAccountRequest("2500", "Bank loan", AccountType.LIABILITY));
        assertThat(loan.active()).isTrue();
        assertThatThrownBy(() -> accountService.createAccount(
                new CreateAccountRequest("2500", "Another", AccountType.ASSET)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("Bank loan");

        journal(today, "Loan received", dr(account("1010"), "10000.00"), cr(loan.id(), "10000.00"));
        accountService.updateAccount(loan.id(), new UpdateAccountRequest("2510", "Term loan - HDFC"));
        accountService.setActive(loan.id(), false);

        AccountBalance after = ledgerReadService.accounts(null).accounts().stream()
                .filter(a -> a.id().equals(loan.id())).findFirst().orElseThrow();
        assertThat(after.code()).isEqualTo("2510");
        assertThat(after.name()).isEqualTo("Term loan - HDFC");
        assertThat(after.active()).isFalse();
        assertThat(after.balance()).isEqualByComparingTo("10000.00");   // deactivating hides nothing

        assertThatThrownBy(() -> journal(today, "Repay", dr(loan.id(), "100.00"), cr(account("1010"), "100.00")))
                .isInstanceOf(BadRequestException.class).hasMessage("Line 1: Term loan - HDFC is inactive");
        accountService.setActive(loan.id(), true);
        journal(today, "Repay", dr(loan.id(), "100.00"), cr(account("1010"), "100.00"));
        assertThat(balance("2510")).isEqualByComparingTo("9900.00");
    }

    @Test
    void theAppsOwnAccountsCannotBeEditedOrDeactivated() {
        Long cash = account("1000");
        Long rent = jdbc.queryForObject("SELECT a.id FROM accounts a JOIN expense_categories c ON c.id = "
                + "a.expense_category_id WHERE a.organization_id = ? AND c.name = 'Rent'", Long.class, orgId);

        assertThatThrownBy(() -> accountService.setActive(cash, false))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("used by the app");
        assertThatThrownBy(() -> accountService.updateAccount(rent, new UpdateAccountRequest("5999", "Office rent")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("rename the category");
        assertThatThrownBy(() -> accountService.updateAccount(account(otherOrgId, "1000"),
                new UpdateAccountRequest("1001", "Petty cash")))
                .isInstanceOf(ResourceNotFoundException.class);

        // The database holds the same rule (V15).
        assertThatThrownBy(() -> jdbc.update("UPDATE accounts SET active = false WHERE id = ?", cash))
                .hasMessageContaining("ck_accounts_app_accounts_active");
    }

    // --- reports from the ledger ---

    private Long issuedInvoiceEntry(LocalDate date) {
        Customer customer = new Customer(organizationRepository.getReferenceById(orgId));
        customer.setCustomerType(CustomerType.BUSINESS);
        customer.setDisplayName("Journal Customer");
        customer.setStateCode("29");
        Long customerId = customerRepository.save(customer).getId();
        InvoiceLineRequest line = new InvoiceLineRequest(null, "Consulting", null, null, null, BigDecimal.ONE,
                new BigDecimal("1000.00"), new BigDecimal("18.00"));
        Long invoiceId = invoiceService.createInvoice(new InvoiceRequest(customerId, date, null, null, null,
                List.of(line))).id();
        invoiceService.issueInvoice(invoiceId);
        paymentService.recordPayment(new PaymentRequest(customerId, date, new BigDecimal("1180.00"), PaymentMode.UPI,
                null, null, List.of(new PaymentAllocationRequest(invoiceId, new BigDecimal("1180.00")))));
        return jdbc.queryForObject("SELECT id FROM journal_entries WHERE organization_id = ? AND kind = "
                + "'INVOICE_ISSUED' AND source_id = ?", Long.class, orgId, invoiceId);
    }

    @Test
    void profitAndLossAndBalanceSheetComeFromTheLedger_andTheBalanceSheetBalances() {
        openingBalances();                                                  // Bank 50000, Cash 5000, capital 55000
        issuedInvoiceEntry(today);                                          // sales 1000 + GST 180, paid by UPI
        Long rentCategory = jdbc.queryForObject("SELECT id FROM expense_categories WHERE organization_id = ? AND "
                + "name = 'Rent'", Long.class, orgId);
        expenseService.createExpense(new ExpenseRequest(today, rentCategory, null, "Rent", new BigDecimal("2000.00"),
                BigDecimal.ZERO, PaymentMode.CASH, null, null));
        AccountBalance interest = accountService.createAccount(
                new CreateAccountRequest("4100", "Interest received", AccountType.INCOME));
        journal(today, "Bank interest", dr(account("1010"), "150.00"), cr(interest.id(), "150.00"));
        // Two years ago, so outside the period and the financial year, but in the balance sheet.
        journal(today.minusYears(2), "Old interest", dr(account("1010"), "70.00"), cr(interest.id(), "70.00"));

        var pnl = ledgerReadService.profitAndLoss(today.withDayOfMonth(1), today);
        assertThat(rows(pnl.income())).containsExactly("4000 1000.00", "4100 150.00");
        assertThat(pnl.expenses()).singleElement().satisfies(e -> {
            assertThat(e.name()).isEqualTo("Rent");
            assertThat(e.amount()).isEqualByComparingTo("2000.00");
        });
        assertThat(pnl.totalIncome()).isEqualByComparingTo("1150.00");
        assertThat(pnl.profit()).isEqualByComparingTo("-850.00");
        // Before the period: only the old interest.
        assertThat(rows(ledgerReadService.profitAndLoss(today.minusYears(3), today.minusDays(1)).income()))
                .containsExactly("4100 70.00");
        // The dashboard's year profit is the same ledger figure.
        assertThat(reportService.dashboard().profitThisFinancialYear()).isEqualByComparingTo("-850.00");

        var sheet = ledgerReadService.balanceSheet(null);
        assertThat(rows(sheet.assets())).containsExactly("1000 3000.00", "1010 51400.00");   // 5000-2000; 50000+1180+150+70
        assertThat(rows(sheet.liabilities())).containsExactly("2100 90.00", "2110 90.00");
        assertThat(rows(sheet.equity())).containsExactly("3000 55000.00");
        assertThat(sheet.profitToDate()).isEqualByComparingTo("-780.00");                    // all time: -850 + 70
        assertThat(sheet.totalEquity()).isEqualByComparingTo("54220.00");
        assertThat(sheet.totalAssets()).isEqualByComparingTo(sheet.totalLiabilitiesAndEquity())
                .isEqualByComparingTo("54400.00");

        // The day before, only the old interest had happened.
        var before = ledgerReadService.balanceSheet(today.minusDays(1));
        assertThat(rows(before.assets())).containsExactly("1010 70.00");
        assertThat(before.profitToDate()).isEqualByComparingTo("70.00");
        assertThat(before.totalLiabilitiesAndEquity()).isEqualByComparingTo("70.00");
    }
}
