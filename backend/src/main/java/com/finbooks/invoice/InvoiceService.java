package com.finbooks.invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.response.PageResponse;
import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerService;
import com.finbooks.item.Item;
import com.finbooks.invoice.pdf.InvoicePdfRenderer;
import com.finbooks.item.ItemService;
import com.finbooks.ledger.EntryKind;
import com.finbooks.ledger.LedgerService;
import com.finbooks.ledger.Posting;
import com.finbooks.ledger.SystemAccount;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.OrganizationResponse;
import com.finbooks.organization.OrganizationService;

/**
 * Business rules for invoices. Every operation is limited to the current organization.
 * Customers and items are read through their services (never their repositories), so
 * their rules, including the organization check, live in one place.
 */
@Service
public class InvoiceService {

    private static final Set<String> SORTABLE_FIELDS =
            Set.of("id", "invoiceDate", "dueDate", "invoiceNumber", "customerName", "total", "createdAt");

    private final InvoiceRepository invoiceRepository;
    private final InvoiceNumberGenerator numberGenerator;
    private final CustomerService customerService;
    private final ItemService itemService;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final InvoicePdfRenderer pdfRenderer;
    private final LedgerService ledgerService;
    private final AuditLog auditLog;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            InvoiceNumberGenerator numberGenerator,
            CustomerService customerService,
            ItemService itemService,
            OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider,
            InvoicePdfRenderer pdfRenderer,
            LedgerService ledgerService,
            AuditLog auditLog) {
        this.invoiceRepository = invoiceRepository;
        this.numberGenerator = numberGenerator;
        this.customerService = customerService;
        this.itemService = itemService;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.pdfRenderer = pdfRenderer;
        this.ledgerService = ledgerService;
        this.auditLog = auditLog;
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceSummaryResponse> listInvoices(
            String search, InvoiceStatus status, Long customerId, boolean unpaid, Pageable pageable) {
        checkSortFields(pageable.getSort());

        List<Specification<Invoice>> conditions = new ArrayList<>();
        conditions.add(InvoiceSpecifications.belongsTo(currentOrganizationId()));
        if (search != null && !search.isBlank()) {
            conditions.add(InvoiceSpecifications.matchesSearch(search));
        }
        if (status != null) {
            conditions.add(InvoiceSpecifications.hasStatus(status));
        }
        if (customerId != null) {
            conditions.add(InvoiceSpecifications.forCustomer(customerId));
        }
        if (unpaid) {
            conditions.add(InvoiceSpecifications.isUnpaid());
        }

        Page<Invoice> page = invoiceRepository.findAll(Specification.allOf(conditions), pageable);
        return PageResponse.from(page, InvoiceSummaryResponse::from);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(Long id) {
        return InvoiceResponse.from(findInvoice(id));
    }

    /**
     * The invoice as a PDF file. Drafts have no number and may still change, so only issued
     * (and void, stamped VOID) invoices can be downloaded. Built on each request, never stored.
     */
    @Transactional(readOnly = true)
    public InvoicePdf getInvoicePdf(Long id) {
        Invoice invoice = findInvoice(id);
        if (invoice.isDraft()) {
            throw new ConflictException("This invoice is a draft; issue it first to download it as a PDF");
        }
        return new InvoicePdf(invoice.getInvoiceNumber() + ".pdf", pdfRenderer.render(InvoiceResponse.from(invoice)));
    }

    @Transactional
    public InvoiceResponse createInvoice(InvoiceRequest request) {
        Invoice invoice = new Invoice(organizationService.getCurrentOrganizationReference());
        fillDraft(invoice, request);
        return InvoiceResponse.from(invoiceRepository.save(invoice));
    }

    /**
     * Works out a draft exactly as saving would (same customer, item and GST rules), but
     * never saves it: the invoice object is never handed to the repository, so it stays a
     * plain Java object that is thrown away after the response. The editor calls this while
     * the user types, so its totals always match what will be stored.
     */
    @Transactional(readOnly = true)
    public InvoiceResponse previewInvoice(InvoiceRequest request) {
        Invoice invoice = new Invoice(organizationService.getCurrentOrganizationReference());
        fillDraft(invoice, request);
        return InvoiceResponse.from(invoice);
    }

    @Transactional
    public InvoiceResponse updateInvoice(Long id, InvoiceRequest request) {
        Invoice invoice = findInvoiceForUpdate(id);
        requireDraft(invoice);
        fillDraft(invoice, request);
        // Flush: deletes the old lines, inserts the new ones and runs @PreUpdate now,
        // so the response has the new line ids and updatedAt.
        invoiceRepository.flush();
        return InvoiceResponse.from(invoice);
    }

    /** Only drafts can be deleted; an issued invoice is voided instead (keeps its number). */
    @Transactional
    public void deleteInvoice(Long id) {
        Invoice invoice = findInvoiceForUpdate(id);
        requireDraft(invoice);
        auditLog.record(AuditAction.INVOICE_DELETED, AuditEntity.INVOICE, invoice.getId(),
                "Deleted a draft invoice to " + invoice.getCustomerName() + " for " + AuditLog.money(invoice.getTotal()));
        invoiceRepository.delete(invoice);
    }

    /**
     * DRAFT -> ISSUED with the next number. Locks are taken in a fixed order, invoice
     * first, then the counter, so two requests can never each hold one and wait for the
     * other (a deadlock).
     */
    @Transactional
    public InvoiceResponse issueInvoice(Long id) {
        Invoice invoice = findInvoiceForUpdate(id);
        if (!invoice.isDraft()) {
            throw new ConflictException("Invoice " + invoice.getInvoiceNumber() + " is already " + invoice.getStatus());
        }
        if (!invoice.getCustomer().isActive()) {
            throw new BadRequestException("Customer '" + invoice.getCustomerName() + "' is inactive");
        }
        // The tax was worked out from the organization's GST details at the last save.
        // If they changed since, issuing would print outdated details and tax.
        OrganizationResponse organization = organizationService.getCurrentOrganization();
        if (!Objects.equals(organization.gstin(), invoice.getOrganizationGstin())
                || !organization.stateCode().equals(invoice.getOrganizationStateCode())) {
            throw new ConflictException("Your organization's GST details changed since this draft was saved; "
                    + "save the draft again to update its tax, then issue it");
        }

        // The name decides no figures, so a rename since the last save needs no new save:
        // the invoice simply gets the name in use on the day it is issued.
        invoice.setSeller(organization.name(), organization.gstin(), organization.stateCode());
        invoice.issue(numberGenerator.nextNumber(currentOrganizationId()), Instant.now());
        invoiceRepository.flush();

        // The sale enters the books: the customer owes the total; sales and the GST owed grow.
        ledgerService.post(EntryKind.INVOICE_ISSUED, invoice.getId(), invoice.getInvoiceDate(),
                "Invoice " + invoice.getInvoiceNumber() + " to " + invoice.getCustomerName(), List.of(
                        Posting.debit(SystemAccount.RECEIVABLE, invoice.getTotal()),
                        Posting.credit(SystemAccount.SALES, invoice.getSubtotal()),
                        Posting.credit(SystemAccount.OUTPUT_CGST, invoice.getCgstAmount()),
                        Posting.credit(SystemAccount.OUTPUT_SGST, invoice.getSgstAmount()),
                        Posting.credit(SystemAccount.OUTPUT_IGST, invoice.getIgstAmount())));
        auditLog.record(AuditAction.INVOICE_ISSUED, AuditEntity.INVOICE, invoice.getId(), "Issued "
                + invoice.getInvoiceNumber() + " to " + invoice.getCustomerName() + " for " + AuditLog.money(invoice.getTotal()));
        return InvoiceResponse.from(invoice);
    }

    /** ISSUED -> VOID. The number and amounts stay, so the sequence has no gaps. */
    @Transactional
    public InvoiceResponse voidInvoice(Long id) {
        Invoice invoice = findInvoiceForUpdate(id);
        if (invoice.getAmountPaid().signum() > 0) {
            throw new ConflictException("Invoice " + invoice.getInvoiceNumber()
                    + " has received payments; delete them before voiding it");
        }
        if (invoice.getStatus() != InvoiceStatus.ISSUED) {
            String which = invoice.isDraft() ? "a draft; delete it instead" : invoice.getStatus().toString();
            throw new ConflictException("Only issued invoices can be voided; this invoice is " + which);
        }
        invoice.markVoid(Instant.now());
        invoiceRepository.flush();
        ledgerService.reverse(EntryKind.INVOICE_ISSUED, invoice.getId(), EntryKind.INVOICE_VOIDED,
                "Invoice " + invoice.getInvoiceNumber() + " voided");
        auditLog.record(AuditAction.INVOICE_VOIDED, AuditEntity.INVOICE, invoice.getId(), "Voided "
                + invoice.getInvoiceNumber() + " to " + invoice.getCustomerName() + " (" + AuditLog.money(invoice.getTotal()) + ")");
        return InvoiceResponse.from(invoice);
    }

    // --- payments (called by PaymentService, inside its transaction) ---

    /**
     * Adds a payment's shares (invoice id -> amount) to the customer's invoices.
     * The invoices are locked in id order first, so two payments at the same moment are
     * checked one after the other and can never together pay more than an invoice's balance.
     *
     * MANDATORY: only callable inside an existing transaction (the payment's), so the
     * invoices and the payment are saved together or not at all.
     *
     * @return the locked invoices, by id, for the payment's allocations to point at
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<Long, Invoice> receivePayment(Long customerId, Map<Long, BigDecimal> shares) {
        Map<Long, Invoice> invoices = lockInvoices(shares.keySet());
        for (Map.Entry<Long, BigDecimal> share : shares.entrySet()) {
            Invoice invoice = invoices.get(share.getKey());
            String name = invoice.isDraft() ? "Draft #" + invoice.getId() : invoice.getInvoiceNumber();
            if (!invoice.getCustomer().getId().equals(customerId)) {
                throw new BadRequestException("Invoice " + name + " belongs to another customer");
            }
            if (!invoice.canReceivePayment()) {
                throw new ConflictException("Invoice " + name + " is " + invoice.getStatus()
                        + "; only issued invoices with a balance due can receive payments");
            }
            if (share.getValue().compareTo(invoice.getBalanceDue()) > 0) {
                throw new ConflictException("Invoice " + name + " has only " + invoice.getBalanceDue()
                        + " due, less than the " + share.getValue() + " applied to it");
            }
            invoice.receivePayment(share.getValue());
        }
        return invoices;
    }

    /** Takes a deleted payment's shares back off its invoices (locked in id order, as above). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reversePayment(Map<Long, BigDecimal> shares) {
        Map<Long, Invoice> invoices = lockInvoices(shares.keySet());
        shares.forEach((invoiceId, amount) -> invoices.get(invoiceId).reversePayment(amount));
    }

    private Map<Long, Invoice> lockInvoices(Collection<Long> ids) {
        Map<Long, Invoice> invoices = new LinkedHashMap<>();
        for (Invoice invoice : invoiceRepository.findAllForUpdate(ids, currentOrganizationId())) {
            invoices.put(invoice.getId(), invoice);
        }
        for (Long id : ids) {
            if (!invoices.containsKey(id)) {
                // Missing, or another organization's: the same answer, so ids reveal nothing.
                throw new BadRequestException("Invoice " + id + " was not found");
            }
        }
        return invoices;
    }

    // --- building a draft from the request ---

    private void fillDraft(Invoice invoice, InvoiceRequest request) {
        Customer customer = customerService.getCustomerForInvoice(request.customerId());
        if (!customer.isActive()) {
            throw new BadRequestException("Customer '" + customer.getDisplayName() + "' is inactive");
        }
        invoice.billTo(customer);

        LocalDate invoiceDate = request.invoiceDate();
        LocalDate dueDate = request.dueDate() != null
                ? request.dueDate()
                : invoiceDate.plusDays(customer.getPaymentTermsDays());
        if (dueDate.isBefore(invoiceDate)) {
            throw new BadRequestException("The due date cannot be before the invoice date");
        }
        invoice.setDates(invoiceDate, dueDate);

        String placeOfSupply = firstNonBlank(request.placeOfSupply(), customer.getStateCode());
        invoice.setPlaceOfSupply(placeOfSupply);
        invoice.setNotes(blankToNull(request.notes()));

        List<InvoiceLine> lines = new ArrayList<>();
        for (int i = 0; i < request.lines().size(); i++) {
            lines.add(toLine(request.lines().get(i), i + 1));
        }
        OrganizationResponse organization = organizationService.getCurrentOrganization();
        invoice.setSeller(organization.name(), organization.gstin(), organization.stateCode());
        invoice.replaceLines(lines);
    }

    /** A request line -> an entity line, filling empty fields from the chosen item. */
    private InvoiceLine toLine(InvoiceLineRequest request, int lineNumber) {
        Item item = null;
        if (request.itemId() != null) {
            item = itemService.getItemForInvoice(request.itemId());
            if (!item.isActive()) {
                throw new BadRequestException("Line " + lineNumber + ": item '" + item.getName() + "' is inactive");
            }
        }

        String name = firstNonBlank(request.name(), item == null ? null : item.getName());
        BigDecimal unitPrice = request.unitPrice() != null ? request.unitPrice()
                : item == null ? null : item.getSellingPrice();
        BigDecimal gstRate = request.gstRate() != null ? request.gstRate()
                : item == null ? null : item.getGstRate();
        if (name == null || unitPrice == null || gstRate == null) {
            throw new BadRequestException(
                    "Line " + lineNumber + ": choose an item, or enter a name, unit price and GST rate");
        }

        return new InvoiceLine(
                item,
                name,
                firstNonBlank(request.description(), item == null ? null : item.getDescription()),
                firstNonBlank(request.hsnSacCode(), item == null ? null : item.getHsnSacCode()),
                firstNonBlank(request.unit(), item == null ? null : item.getUnit()),
                request.quantity(),
                // Two decimals, as stored (250 -> 250.00), so the response matches the database.
                // @Digits already allows no more than two, so nothing is ever rounded away here.
                unitPrice.setScale(2, RoundingMode.UNNECESSARY),
                gstRate.setScale(2, RoundingMode.UNNECESSARY));
    }

    // --- helpers ---

    private Invoice findInvoice(Long id) {
        return invoiceRepository.findByIdAndOrganizationId(id, currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", id));
    }

    private Invoice findInvoiceForUpdate(Long id) {
        return invoiceRepository.findForUpdate(id, currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", id));
    }

    private static void requireDraft(Invoice invoice) {
        if (!invoice.isDraft()) {
            throw new ConflictException("Invoice " + invoice.getInvoiceNumber() + " is "
                    + invoice.getStatus() + "; only draft invoices can be changed or deleted");
        }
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

    private static String firstNonBlank(String preferred, String fallback) {
        String value = blankToNull(preferred);
        return value != null ? value : blankToNull(fallback);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
