package com.finbooks.invoice;

import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import com.finbooks.ledger.LedgerService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.finbooks.common.exception.ConflictException;
import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerRepository;
import com.finbooks.customer.CustomerType;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.user.CurrentUserProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationRepository;

/**
 * Issues invoices from several threads at the same moment against real PostgreSQL.
 *
 * Not @DataJpaTest: locks only matter between separate transactions that really commit,
 * and @DataJpaTest wraps a whole test in one transaction that is rolled back. So this test
 * commits for real and deletes its own rows afterwards. It uses its own organization, so
 * the development data and the Demo Company's counter are never touched.
 */
@SpringBootTest
class InvoiceIssueConcurrencyTest {

    private static final int THREADS = 8;

    // Every service call in this test acts for the test organization.
    @MockitoBean
    private CurrentOrganizationProvider currentOrganizationProvider;

    // Not used here, but mocking the organization provider above replaces the bean that also
    // supplies the current user (TokenIdentity), so this one needs a stand-in too.
    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private LedgerService ledgerService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long orgId;
    private Long customerId;

    @BeforeEach
    void setUp() {
        // These tests call services directly with no logged-in user: audit rows get none.
        when(currentUserProvider.getCurrentUserId()).thenReturn(null);
        orgId = organizationRepository.save(new Organization("Concurrency Test Org", null, "29", "INR")).getId();
        when(currentOrganizationProvider.getCurrentOrganizationId()).thenReturn(orgId);
        // The accounts sign-up would have given it, so issuing can post to the ledger.
        new TransactionTemplate(transactionManager).executeWithoutResult(
                status -> ledgerService.createDefaultAccounts(organizationRepository.getReferenceById(orgId)));

        Customer customer = new Customer(organizationRepository.getReferenceById(orgId));
        customer.setCustomerType(CustomerType.BUSINESS);
        customer.setDisplayName("Concurrency Test Customer");
        customer.setStateCode("29");
        customerId = customerRepository.save(customer).getId();
    }

    @AfterEach
    void cleanUp() {
        jdbc.queryForObject("SELECT purge_organization_ledger(?)", Object.class, orgId);  // the ledger only goes this way
        jdbc.update("DELETE FROM invoices WHERE organization_id = ?", orgId);   // lines go by CASCADE
        jdbc.update("DELETE FROM invoice_number_sequences WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM customers WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM organizations WHERE id = ?", orgId);
    }

    private Long createDraft() {
        InvoiceLineRequest line = new InvoiceLineRequest(null, "Test service", null, null, null,
                BigDecimal.ONE, new BigDecimal("100.00"), new BigDecimal("18.00"));
        return invoiceService.createInvoice(
                new InvoiceRequest(customerId, LocalDate.of(2026, 12, 23), null, null, null, List.of(line))).id();
    }

    /** Starts every task at the same instant (a starting gun) and returns their futures. */
    private static <T> List<Future<T>> runAtOnce(List<Callable<T>> tasks) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch startingGun = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (Callable<T> task : tasks) {
            futures.add(pool.submit(() -> {
                startingGun.await();
                return task.call();
            }));
        }
        startingGun.countDown();
        pool.shutdown();
        pool.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS);
        return futures;
    }

    @Test
    void draftsIssuedAtTheSameMomentGetConsecutiveNumbersWithoutDuplicates() throws Exception {
        List<Callable<String>> issues = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            Long draftId = createDraft();
            issues.add(() -> invoiceService.issueInvoice(draftId).invoiceNumber());
        }

        List<String> numbers = new ArrayList<>();
        for (Future<String> future : runAtOnce(issues)) {
            numbers.add(future.get());   // re-throws if any issue failed
        }

        assertThat(numbers).containsExactlyInAnyOrder(
                "INV-000001", "INV-000002", "INV-000003", "INV-000004",
                "INV-000005", "INV-000006", "INV-000007", "INV-000008");
        assertThat(nextNumber()).isEqualTo(THREADS + 1);
    }

    @Test
    void theSameDraftIssuedTwiceAtOnceIsIssuedOnlyOnce() throws Exception {
        Long draftId = createDraft();
        Callable<String> issue = () -> invoiceService.issueInvoice(draftId).invoiceNumber();

        int issued = 0;
        int refused = 0;
        for (Future<String> future : runAtOnce(List.of(issue, issue))) {
            try {
                assertThat(future.get()).isEqualTo("INV-000001");
                issued++;
            } catch (ExecutionException e) {
                assertThat(e.getCause()).isInstanceOf(ConflictException.class);
                refused++;
            }
        }

        assertThat(issued).isEqualTo(1);
        assertThat(refused).isEqualTo(1);
        assertThat(nextNumber()).isEqualTo(2);   // the counter moved once: no number was lost
    }

    private long nextNumber() {
        return jdbc.queryForObject(
                "SELECT next_number FROM invoice_number_sequences WHERE organization_id = ?", Long.class, orgId);
    }
}
