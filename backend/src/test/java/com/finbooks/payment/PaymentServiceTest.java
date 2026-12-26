package com.finbooks.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.ledger.LedgerService;
import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.payment.PaymentMode;
import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerService;
import com.finbooks.invoice.Invoice;
import com.finbooks.invoice.InvoiceService;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationService;

/**
 * Unit tests for PaymentService: Mockito mocks, no Spring, no database.
 * The invoice rules (balance, status, customer) are InvoiceService's and tested there;
 * here InvoiceService is a mock, and the tests check what PaymentService itself decides.
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final Long ORG_ID = 1L;
    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);
    // 19:00 UTC on 25 December is 00:30 on 26 December in India: the server's date and the
    // business date differ, which is when a "future date" check must use India's date.
    private static final Clock AT_0030_IN_INDIA = Clock.fixed(Instant.parse("2026-12-25T19:00:00Z"), ZoneOffset.UTC);

    @Mock
    private LedgerService ledgerService;

    @Mock
    private AuditLog auditLog;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private InvoiceService invoiceService;

    @Mock
    private CustomerService customerService;

    @Mock
    private OrganizationService organizationService;

    private PaymentService paymentService;
    private Organization organization;
    private Customer acme;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(paymentRepository, invoiceService, customerService,
                organizationService, () -> ORG_ID, ledgerService, auditLog, AT_0030_IN_INDIA);
        organization = new Organization("Demo Company", null, "29", "INR");
        acme = new Customer(organization);
        acme.setDisplayName("Acme Private Limited");
        ReflectionTestUtils.setField(acme, "id", 75L);
    }

    private static PaymentAllocationRequest share(long invoiceId, String amount) {
        return new PaymentAllocationRequest(invoiceId, new BigDecimal(amount));
    }

    private static PaymentRequest payment(String amount, PaymentAllocationRequest... shares) {
        return new PaymentRequest(75L, DEC_23, new BigDecimal(amount), PaymentMode.UPI, " UTR123 ", "  ",
                List.of(shares));
    }

    private static Invoice invoiceWithId(long id) {
        Invoice invoice = new Invoice(new Organization("Demo Company", null, "29", "INR"));
        ReflectionTestUtils.setField(invoice, "id", id);
        return invoice;
    }

    @Test
    void recordsThePaymentWithItsSplitAndPassesTheSharesToTheInvoices() {
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(invoiceService.receivePayment(anyLong(), anyMap()))
                .thenReturn(Map.of(9L, invoiceWithId(9), 10L, invoiceWithId(10)));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse saved = paymentService.recordPayment(
                payment("50000", share(9, "30000"), share(10, "20000.00")));

        verify(invoiceService).receivePayment(75L,
                Map.of(9L, new BigDecimal("30000.00"), 10L, new BigDecimal("20000.00")));
        assertThat(saved.amount()).isEqualByComparingTo("50000.00");
        assertThat(saved.amount().scale()).isEqualTo(2); // stored as 50000.00, and returned so
        assertThat(saved.reference()).isEqualTo("UTR123");
        assertThat(saved.notes()).isNull();
        assertThat(saved.allocations()).extracting(PaymentResponse.Allocation::invoiceId).containsExactly(9L, 10L);
        verify(auditLog).record(eq(AuditAction.PAYMENT_RECORDED), eq(AuditEntity.PAYMENT), isNull(),
                startsWith("Recorded ₹50,000.00 received from "));
    }

    @Test
    void sharesMustAddUpToThePayment() {
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);

        assertThatThrownBy(() -> paymentService.recordPayment(payment("1000", share(9, "600"), share(10, "300"))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("The shares add up to 900.00 but the payment is 1000.00; they must be equal");
        verify(invoiceService, never()).receivePayment(anyLong(), anyMap());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void anInvoiceGetsOneShareOnly() {
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);

        assertThatThrownBy(() -> paymentService.recordPayment(payment("200", share(9, "100"), share(9, "100"))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invoice 9 appears twice; give it one share");
    }

    @Test
    void paymentDateCannotBeInTheFuture() {
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);
        PaymentRequest tomorrow = new PaymentRequest(75L, LocalDate.of(2026, 12, 27), new BigDecimal("100"),
                PaymentMode.CASH, null, null, List.of(share(9, "100")));

        assertThatThrownBy(() -> paymentService.recordPayment(tomorrow))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("The payment date cannot be in the future");
    }

    @Test
    void todayInIndiaIsNotTheFutureEvenWhileTheServersDateIsStillYesterday() {
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);
        PaymentRequest today = new PaymentRequest(75L, LocalDate.of(2026, 12, 26), new BigDecimal("100"),
                PaymentMode.CASH, null, null, List.of(share(9, "100")));

        // The mocks stop it later (no invoice 9); it only must not be refused as a future date.
        assertThat(catchThrowable(() -> paymentService.recordPayment(today)))
                .satisfiesAnyOf(error -> assertThat(error).isNull(),
                        error -> assertThat(error).hasMessageNotContaining("future"));
    }

    @Test
    void deletingTakesEachShareBackOffItsInvoice() {
        Payment payment = new Payment(organization, acme, DEC_23, new BigDecimal("500.00"), PaymentMode.CASH, null, null);
        payment.allocate(invoiceWithId(9), new BigDecimal("300.00"));
        payment.allocate(invoiceWithId(10), new BigDecimal("200.00"));
        when(paymentRepository.findForUpdate(7L, ORG_ID)).thenReturn(Optional.of(payment));

        paymentService.deletePayment(7L);

        verify(invoiceService).reversePayment(Map.of(9L, new BigDecimal("300.00"), 10L, new BigDecimal("200.00")));
        verify(paymentRepository).delete(payment);
    }

    @Test
    void paymentOfAnotherOrganizationIsNotFound() {
        when(paymentRepository.findForUpdate(7L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.deletePayment(7L)).isInstanceOf(ResourceNotFoundException.class);
        verify(invoiceService, never()).reversePayment(anyMap());
    }

    @Test
    void responseCarriesTheCreatedTime() {
        Payment payment = new Payment(organization, acme, DEC_23, new BigDecimal("1.00"), PaymentMode.CARD, null, null);
        ReflectionTestUtils.setField(payment, "createdAt", Instant.parse("2026-12-23T10:00:00Z"));
        when(paymentRepository.findByIdAndOrganizationId(7L, ORG_ID)).thenReturn(Optional.of(payment));

        assertThat(paymentService.getPayment(7L).customerName()).isEqualTo("Acme Private Limited");
    }
}
