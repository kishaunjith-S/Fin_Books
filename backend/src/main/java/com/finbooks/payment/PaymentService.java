package com.finbooks.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.time.IndianDates;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.payment.PaymentMode;
import com.finbooks.common.response.PageResponse;
import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerService;
import com.finbooks.invoice.Invoice;
import com.finbooks.invoice.InvoiceService;
import com.finbooks.ledger.EntryKind;
import com.finbooks.ledger.LedgerService;
import com.finbooks.ledger.Posting;
import com.finbooks.ledger.SystemAccount;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.OrganizationService;

/**
 * Business rules for customer payments. Invoices are changed only through InvoiceService
 * (receivePayment / reversePayment), which owns the rules for invoice balances and statuses.
 */
@Service
public class PaymentService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "paymentDate", "amount", "createdAt");

    private final PaymentRepository paymentRepository;
    private final InvoiceService invoiceService;
    private final CustomerService customerService;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final LedgerService ledgerService;
    private final AuditLog auditLog;
    private final Clock clock;

    public PaymentService(
            PaymentRepository paymentRepository,
            InvoiceService invoiceService,
            CustomerService customerService,
            OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider,
            LedgerService ledgerService,
            AuditLog auditLog,
            Clock clock) {
        this.paymentRepository = paymentRepository;
        this.invoiceService = invoiceService;
        this.customerService = customerService;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.ledgerService = ledgerService;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentSummaryResponse> listPayments(
            String search, Long customerId, PaymentMode mode, Pageable pageable) {
        checkSortFields(pageable.getSort());

        List<Specification<Payment>> conditions = new ArrayList<>();
        conditions.add(PaymentSpecifications.belongsTo(currentOrganizationId()));
        if (search != null && !search.isBlank()) {
            conditions.add(PaymentSpecifications.matchesSearch(search));
        }
        if (customerId != null) {
            conditions.add(PaymentSpecifications.forCustomer(customerId));
        }
        if (mode != null) {
            conditions.add(PaymentSpecifications.hasMode(mode));
        }

        Page<Payment> page = paymentRepository.findAll(Specification.allOf(conditions), pageable);
        return PageResponse.from(page, PaymentSummaryResponse::from);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(Long id) {
        return PaymentResponse.from(findPayment(id));
    }

    /** The payments one invoice received (for the invoice page). Another organization's invoice -> empty. */
    @Transactional(readOnly = true)
    public List<InvoicePaymentResponse> listPaymentsForInvoice(Long invoiceId) {
        return paymentRepository.findAllocationsForInvoice(invoiceId, currentOrganizationId()).stream()
                .map(InvoicePaymentResponse::from)
                .toList();
    }

    /**
     * Records a payment and adds its shares to the invoices, in one transaction: if any
     * invoice cannot take its share, nothing at all is saved.
     */
    @Transactional
    public PaymentResponse recordPayment(PaymentRequest request) {
        Customer customer = customerService.getCustomerForInvoice(request.customerId());
        // India's date, not the server's (UTC): at 00:30 in India, today is already the new day.
        if (request.paymentDate().isAfter(IndianDates.today(clock))) {
            throw new BadRequestException("The payment date cannot be in the future");
        }

        // Two decimals, as stored (500 -> 500.00). @Digits allows no more, so nothing is rounded.
        BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
        Map<Long, BigDecimal> shares = new LinkedHashMap<>();
        BigDecimal allocated = BigDecimal.ZERO;
        for (PaymentAllocationRequest allocation : request.allocations()) {
            BigDecimal share = allocation.amount().setScale(2, RoundingMode.UNNECESSARY);
            if (shares.put(allocation.invoiceId(), share) != null) {
                throw new BadRequestException("Invoice " + allocation.invoiceId() + " appears twice; give it one share");
            }
            allocated = allocated.add(share);
        }
        // compareTo, not equals: for BigDecimal, equals also compares the scale (500.0 != 500.00).
        if (allocated.compareTo(amount) != 0) {
            throw new BadRequestException("The shares add up to " + allocated
                    + " but the payment is " + amount + "; they must be equal");
        }

        Map<Long, Invoice> invoices = invoiceService.receivePayment(customer.getId(), shares);

        Payment payment = new Payment(organizationService.getCurrentOrganizationReference(), customer,
                request.paymentDate(), amount, request.mode(),
                blankToNull(request.reference()), blankToNull(request.notes()));
        shares.forEach((invoiceId, share) -> payment.allocate(invoices.get(invoiceId), share));
        Payment saved = paymentRepository.save(payment);

        // Money arrives (cash or bank) and the customer owes that much less.
        ledgerService.post(EntryKind.PAYMENT_RECEIVED, saved.getId(), saved.getPaymentDate(),
                "Payment from " + customer.getDisplayName(), List.of(
                        Posting.debit(SystemAccount.forPaymentMode(saved.getMode()), amount),
                        Posting.credit(SystemAccount.RECEIVABLE, amount)));
        auditLog.record(AuditAction.PAYMENT_RECORDED, AuditEntity.PAYMENT, saved.getId(),
                "Recorded " + AuditLog.money(amount) + " received from " + customer.getDisplayName());
        return PaymentResponse.from(saved);
    }

    /** Deletes a payment and takes its money back off its invoices (their statuses go back too). */
    @Transactional
    public void deletePayment(Long id) {
        Payment payment = paymentRepository.findForUpdate(id, currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment", id));

        Map<Long, BigDecimal> shares = new LinkedHashMap<>();
        payment.getAllocations().forEach(a -> shares.put(a.getInvoice().getId(), a.getAmount()));
        invoiceService.reversePayment(shares);
        ledgerService.reverse(EntryKind.PAYMENT_RECEIVED, payment.getId(), EntryKind.PAYMENT_DELETED,
                "Payment from " + payment.getCustomer().getDisplayName() + " deleted");
        auditLog.record(AuditAction.PAYMENT_DELETED, AuditEntity.PAYMENT, payment.getId(), "Deleted the payment of "
                + AuditLog.money(payment.getAmount()) + " from " + payment.getCustomer().getDisplayName()
                + " received on " + payment.getPaymentDate());

        paymentRepository.delete(payment);
    }

    // --- helpers ---

    private Payment findPayment(Long id) {
        return paymentRepository.findByIdAndOrganizationId(id, currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment", id));
    }

    private Long currentOrganizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }

    private static void checkSortFields(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new BadRequestException(
                        "Cannot sort by '" + order.getProperty() + "'. Allowed: " + SORTABLE_FIELDS);
            }
        }
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
