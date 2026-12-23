package com.finbooks.payment;

import java.net.URI;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.finbooks.common.payment.PaymentMode;
import com.finbooks.common.response.PageResponse;

import jakarta.validation.Valid;

/** Customer payments. No PUT: a payment is deleted and recorded again, never edited. */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /** GET /api/payments?search=utr&customerId=75&mode=UPI&page=0 (all optional). Newest first. */
    @GetMapping
    public PageResponse<PaymentSummaryResponse> listPayments(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) PaymentMode mode,
            @PageableDefault(size = 20, sort = {"paymentDate", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return paymentService.listPayments(search, customerId, mode, pageable);
    }

    @GetMapping("/{id}")
    public PaymentResponse getPayment(@PathVariable Long id) {
        return paymentService.getPayment(id);
    }

    /** GET /api/payments/for-invoice/12: the payments invoice 12 received, oldest first. */
    @GetMapping("/for-invoice/{invoiceId}")
    public List<InvoicePaymentResponse> listPaymentsForInvoice(@PathVariable Long invoiceId) {
        return paymentService.listPaymentsForInvoice(invoiceId);
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> recordPayment(@Valid @RequestBody PaymentRequest request) {
        PaymentResponse created = paymentService.recordPayment(request);
        return ResponseEntity.created(URI.create("/api/payments/" + created.id())).body(created);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePayment(@PathVariable Long id) {
        paymentService.deletePayment(id);
    }
}
