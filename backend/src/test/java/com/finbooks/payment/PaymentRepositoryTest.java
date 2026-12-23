package com.finbooks.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;

import com.finbooks.common.payment.PaymentMode;
import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerRepository;
import com.finbooks.customer.CustomerType;
import com.finbooks.invoice.Invoice;
import com.finbooks.invoice.InvoiceLine;
import com.finbooks.invoice.InvoiceRepository;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationRepository;

import jakarta.persistence.EntityManager;

/**
 * Payments and the V10 checks against real PostgreSQL; each test is rolled back afterwards.
 * PostgreSQL aborts a transaction after a failed statement, so each test makes at most one
 * change the database rejects.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PaymentRepositoryTest {

    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    private Organization org;
    private Customer customer;
    private Invoice invoice;

    @BeforeEach
    void setUp() {
        org = organizationRepository.save(new Organization("Test Org", null, "29", "INR"));
        customer = new Customer(org);
        customer.setCustomerType(CustomerType.BUSINESS);
        customer.setDisplayName("Test Customer");
        customer.setStateCode("29");
        customerRepository.save(customer);

        // Not GST-registered, so no tax: total = 1000.00.
        invoice = new Invoice(org);
        invoice.billTo(customer);
        invoice.setDates(DEC_23, DEC_23.plusDays(30));
        invoice.setSeller("Test Org", null, "29");
        invoice.setPlaceOfSupply("29");
        invoice.replaceLines(List.of(new InvoiceLine(null, "Service", null, null, null,
                BigDecimal.ONE, new BigDecimal("1000.00"), new BigDecimal("18.00"))));
        invoice.issue("TST-000001", Instant.parse("2026-12-23T10:00:00Z"));
        invoiceRepository.saveAndFlush(invoice);
    }

    private Payment pay(String amount) {
        invoice.receivePayment(new BigDecimal(amount));
        Payment payment = new Payment(org, customer, DEC_23, new BigDecimal(amount), PaymentMode.UPI, "UTR1", null);
        payment.allocate(invoice, new BigDecimal(amount));
        return paymentRepository.saveAndFlush(payment);
    }

    @Test
    void paymentIsSavedWithItsSplitAndTheInvoiceStatus() {
        Payment saved = pay("400.00");
        entityManager.clear();

        Payment loaded = paymentRepository.findByIdAndOrganizationId(saved.getId(), org.getId()).orElseThrow();
        assertThat(loaded.getAllocations()).hasSize(1);
        assertThat(loaded.getAllocations().getFirst().getAmount()).isEqualByComparingTo("400.00");
        assertThat(jdbc.queryForObject("SELECT status FROM invoices WHERE id = ?", String.class, invoice.getId()))
                .isEqualTo("PARTIALLY_PAID");
    }

    @Test
    void deletingAPaymentDeletesItsSplit() {
        Payment saved = pay("1000.00");
        invoice.reversePayment(new BigDecimal("1000.00"));
        paymentRepository.delete(saved);
        paymentRepository.flush();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM payment_allocations WHERE payment_id = ?",
                Integer.class, saved.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM invoices WHERE id = ?", String.class, invoice.getId()))
                .isEqualTo("ISSUED");
    }

    @Test
    void listSearchesByReferenceAndLoadsCustomersInTheSameQuery() {
        pay("100.00");
        entityManager.clear();

        var page = paymentRepository.findAll(
                Specification.allOf(PaymentSpecifications.belongsTo(org.getId()), PaymentSpecifications.matchesSearch("utr")),
                PageRequest.of(0, 20, Sort.by("paymentDate")));

        assertThat(page.getContent()).hasSize(1);
        // The @EntityGraph join loaded the customer already: no lazy proxy left to load.
        assertThat(Hibernate.isInitialized(page.getContent().getFirst().getCustomer())).isTrue();
    }

    @Test
    void statusMustMatchTheAmountPaid() {
        // PAID with only part of the total paid.
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE invoices SET status = 'PAID', amount_paid = 10 WHERE id = ?", invoice.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void amountPaidCannotExceedTheTotal() {
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE invoices SET status = 'PAID', amount_paid = 1000.01 WHERE id = ?", invoice.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void voidInvoiceCannotKeepPayments() {
        pay("100.00");

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE invoices SET status = 'VOID', voided_at = now() WHERE id = ?", invoice.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void customerWithPaymentsCannotBeDeleted() {
        // A second customer with a payment but no invoices, so only the payment can block the delete.
        Customer payer = new Customer(org);
        payer.setCustomerType(CustomerType.INDIVIDUAL);
        payer.setDisplayName("Payer Only");
        payer.setStateCode("29");
        customerRepository.saveAndFlush(payer);
        paymentRepository.saveAndFlush(new Payment(org, payer, DEC_23, new BigDecimal("5.00"), PaymentMode.CASH, null, null));

        assertThatThrownBy(() -> jdbc.update("DELETE FROM customers WHERE id = ?", payer.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void paymentAmountMustBePositive() {
        Payment saved = pay("100.00");

        assertThatThrownBy(() -> jdbc.update("UPDATE payments SET amount = 0 WHERE id = ?", saved.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
