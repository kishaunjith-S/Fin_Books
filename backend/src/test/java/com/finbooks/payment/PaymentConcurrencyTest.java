package com.finbooks.payment;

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
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.payment.PaymentMode;
import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerRepository;
import com.finbooks.customer.CustomerType;
import com.finbooks.invoice.InvoiceLineRequest;
import com.finbooks.invoice.InvoiceRequest;
import com.finbooks.invoice.InvoiceService;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.user.CurrentUserProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationRepository;

/**
 * Records payments from several threads at the same moment against real PostgreSQL.
 * Like InvoiceIssueConcurrencyTest: real commits, its own organization, cleaned up afterwards.
 */
@SpringBootTest
class PaymentConcurrencyTest {

    private static final int THREADS = 8;
    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);

    @MockitoBean
    private CurrentOrganizationProvider currentOrganizationProvider;

    // Not used here, but mocking the organization provider above replaces the bean that also
    // supplies the current user (TokenIdentity), so this one needs a stand-in too.
    @MockitoBean
    private CurrentUserProvider currentUserProvider;

    @Autowired
    private PaymentService paymentService;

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
        // No GSTIN: no tax, so an invoice of 1000.00 totals exactly 1000.00.
        orgId = organizationRepository.save(new Organization("Payment Concurrency Org", null, "29", "INR")).getId();
        when(currentOrganizationProvider.getCurrentOrganizationId()).thenReturn(orgId);
        // The accounts sign-up would have given it, so issuing can post to the ledger.
        new TransactionTemplate(transactionManager).executeWithoutResult(
                status -> ledgerService.createDefaultAccounts(organizationRepository.getReferenceById(orgId)));

        Customer customer = new Customer(organizationRepository.getReferenceById(orgId));
        customer.setCustomerType(CustomerType.BUSINESS);
        customer.setDisplayName("Payment Concurrency Customer");
        customer.setStateCode("29");
        customerId = customerRepository.save(customer).getId();
    }

    @AfterEach
    void cleanUp() {
        jdbc.queryForObject("SELECT purge_organization_ledger(?)", Object.class, orgId);  // the ledger only goes this way
        jdbc.update("DELETE FROM payments WHERE organization_id = ?", orgId);  // allocations go by CASCADE
        jdbc.update("DELETE FROM invoices WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM invoice_number_sequences WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM customers WHERE organization_id = ?", orgId);
        jdbc.update("DELETE FROM organizations WHERE id = ?", orgId);
    }

    /** An issued invoice of 1000.00. */
    private Long issuedInvoice() {
        InvoiceLineRequest line = new InvoiceLineRequest(null, "Service", null, null, null,
                BigDecimal.ONE, new BigDecimal("1000.00"), new BigDecimal("0.00"));
        Long id = invoiceService.createInvoice(
                new InvoiceRequest(customerId, DEC_23, null, null, null, List.of(line))).id();
        invoiceService.issueInvoice(id);
        return id;
    }

    private PaymentRequest payment(String amount, PaymentAllocationRequest... shares) {
        return new PaymentRequest(customerId, DEC_23, new BigDecimal(amount), PaymentMode.UPI, null, null,
                List.of(shares));
    }

    private static PaymentAllocationRequest share(Long invoiceId, String amount) {
        return new PaymentAllocationRequest(invoiceId, new BigDecimal(amount));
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
        pool.awaitTermination(30, TimeUnit.SECONDS);
        return futures;
    }

    private BigDecimal amountPaid(Long invoiceId) {
        return jdbc.queryForObject("SELECT amount_paid FROM invoices WHERE id = ?", BigDecimal.class, invoiceId);
    }

    private BigDecimal allocated(Long invoiceId) {
        return jdbc.queryForObject(
                "SELECT coalesce(sum(amount), 0) FROM payment_allocations WHERE invoice_id = ?", BigDecimal.class, invoiceId);
    }

    @Test
    void paymentsAtTheSameMomentNeverPayMoreThanTheBalance() throws Exception {
        Long invoiceId = issuedInvoice();

        // 8 payments of 300 for an invoice of 1000: only 3 fit (900); 5 must be refused.
        List<Callable<PaymentResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> paymentService.recordPayment(payment("300", share(invoiceId, "300"))));
        }

        int recorded = 0;
        int refused = 0;
        for (Future<PaymentResponse> future : runAtOnce(tasks)) {
            try {
                future.get();
                recorded++;
            } catch (ExecutionException e) {
                assertThat(e.getCause()).isInstanceOf(ConflictException.class);
                refused++;
            }
        }

        assertThat(recorded).isEqualTo(3);
        assertThat(refused).isEqualTo(5);
        assertThat(amountPaid(invoiceId)).isEqualByComparingTo("900.00");
        assertThat(allocated(invoiceId)).isEqualByComparingTo("900.00");  // stored total = sum of shares
        assertThat(jdbc.queryForObject("SELECT status FROM invoices WHERE id = ?", String.class, invoiceId))
                .isEqualTo("PARTIALLY_PAID");
    }

    @Test
    void paymentsSplitAcrossTheSameInvoicesInOppositeOrdersDoNotDeadlock() throws Exception {
        Long first = issuedInvoice();
        Long second = issuedInvoice();

        // Half list the invoices as (first, second), half as (second, first). Locking in the
        // order given would let two payments each hold one invoice and wait for the other.
        List<Callable<PaymentResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            boolean reversed = i % 2 == 1;
            tasks.add(() -> paymentService.recordPayment(reversed
                    ? payment("20", share(second, "10"), share(first, "10"))
                    : payment("20", share(first, "10"), share(second, "10"))));
        }

        for (Future<PaymentResponse> future : runAtOnce(tasks)) {
            future.get(); // throws if any payment failed (a deadlock would abort one)
        }

        assertThat(amountPaid(first)).isEqualByComparingTo("80.00");
        assertThat(amountPaid(second)).isEqualByComparingTo("80.00");
    }
}
