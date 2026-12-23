package com.finbooks.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.payment.PaymentMode;

/** Web-layer tests: URLs, status codes, JSON, validation. Service is mocked. */
@WebMvcTest(PaymentController.class)
// Web layer only: security filters are left out here and tested with the whole app in security/.
@AutoConfigureMockMvc(addFilters = false)
class PaymentControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private PaymentService paymentService;

    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);

    private final PaymentResponse payment = new PaymentResponse(7L, 75L, "Acme Private Limited", DEC_23,
            new BigDecimal("1475.00"), PaymentMode.UPI, "UTR123", null,
            List.of(new PaymentResponse.Allocation(12L, "INV-000001", DEC_23, new BigDecimal("1475.00"),
                    new BigDecimal("1475.00"))),
            Instant.parse("2026-12-23T10:00:00Z"));

    @Test
    void recordReturns201WithLocationAndTheSplit() {
        when(paymentService.recordPayment(any())).thenReturn(payment);

        MvcTestResult result = mvc.post().uri("/api/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId": 75, "paymentDate": "2026-12-23", "amount": "1475.00", "mode": "UPI",
                         "reference": "UTR123", "allocations": [{"invoiceId": 12, "amount": "1475.00"}]}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/payments/7");
        assertThat(result).bodyJson().extractingPath("$.allocations[0].invoiceNumber").isEqualTo("INV-000001");
        assertThat(result).bodyJson().extractingPath("$.mode").isEqualTo("UPI");
    }

    @Test
    void sharesAreValidatedByTheirPosition() {
        MvcTestResult result = mvc.post().uri("/api/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId": 75, "paymentDate": "2026-12-23", "amount": "10", "mode": "CASH",
                         "allocations": [{"invoiceId": 12, "amount": "10"}, {"invoiceId": 13, "amount": "0"}]}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors['allocations[1].amount']")
                .isEqualTo("must be greater than 0");
        verify(paymentService, never()).recordPayment(any());
    }

    @Test
    void paymentNeedsACustomerDateAmountModeAndAShare() {
        MvcTestResult result = mvc.post().uri("/api/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"allocations\": []}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.customerId").isEqualTo("must not be null");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.mode").isEqualTo("must not be null");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.allocations").isEqualTo("must not be empty");
    }

    @Test
    void overpayingReturns409() {
        when(paymentService.recordPayment(any())).thenThrow(
                new ConflictException("Invoice INV-000001 has only 475.00 due, less than the 500.00 applied to it"));

        MvcTestResult result = mvc.post().uri("/api/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId": 75, "paymentDate": "2026-12-23", "amount": "500", "mode": "CASH",
                         "allocations": [{"invoiceId": 12, "amount": "500"}]}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(result).bodyJson().extractingPath("$.detail").asString().contains("only 475.00 due");
    }

    @Test
    void paymentsOfAnInvoiceAreListed() {
        when(paymentService.listPaymentsForInvoice(12L)).thenReturn(List.of(
                new InvoicePaymentResponse(7L, DEC_23, PaymentMode.UPI, "UTR123", new BigDecimal("1000.00"))));

        MvcTestResult result = mvc.get().uri("/api/payments/for-invoice/12").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$[0].amountApplied").isEqualTo(1000.00);
    }

    @Test
    void thereIsNoEditingOnlyDeleting() {
        assertThat(mvc.put().uri("/api/payments/7").contentType(MediaType.APPLICATION_JSON).content("{}").exchange())
                .hasStatus(HttpStatus.METHOD_NOT_ALLOWED);

        assertThat(mvc.delete().uri("/api/payments/7").exchange()).hasStatus(HttpStatus.NO_CONTENT);
        verify(paymentService).deletePayment(7L);
    }
}
