package com.finbooks.invoice;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import com.finbooks.customer.Customer;
import com.finbooks.organization.Organization;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * JPA entity mapped to the "invoices" table (V6__create_invoices.sql).
 *
 * The totals have no setters: they are only ever the sum of the lines, worked out in
 * replaceLines(). So an Invoice object cannot hold totals that disagree with its lines.
 */
@Entity
@Table(name = "invoices")
public class Invoice {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(name = "invoice_number", length = 16)
    private String invoiceNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private InvoiceStatus status;

    // DATE <-> LocalDate: a calendar date with no time and no time zone.
    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "customer_name", nullable = false, length = 150)
    private String customerName;

    @Column(name = "customer_gstin", length = 15)
    private String customerGstin;

    @Column(name = "billing_address_line1", length = 200)
    private String billingAddressLine1;

    @Column(name = "billing_address_line2", length = 200)
    private String billingAddressLine2;

    @Column(name = "billing_city", length = 100)
    private String billingCity;

    @Column(name = "billing_postal_code", length = 6)
    private String billingPostalCode;

    // The seller, copied from the organization: name (V9), GST details (V8). No GSTIN -> no GST.
    @Column(name = "organization_name", nullable = false, length = 150)
    private String organizationName;

    @Column(name = "organization_gstin", length = 15)
    private String organizationGstin;

    @Column(name = "organization_state_code", nullable = false, length = 2)
    private String organizationStateCode;

    @Column(name = "place_of_supply", nullable = false, length = 2)
    private String placeOfSupply;

    @Column(name = "subtotal", nullable = false, precision = 15, scale = 2)
    private BigDecimal subtotal = ZERO;

    @Column(name = "cgst_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal cgstAmount = ZERO;

    @Column(name = "sgst_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal sgstAmount = ZERO;

    @Column(name = "igst_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal igstAmount = ZERO;

    @Column(name = "total", nullable = false, precision = 15, scale = 2)
    private BigDecimal total = ZERO;

    // How much of the total has been paid (V10). Changed only by receivePayment and
    // reversePayment, which also set the status to match.
    @Column(name = "amount_paid", nullable = false, precision = 15, scale = 2)
    private BigDecimal amountPaid = ZERO;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "issued_at")
    private Instant issuedAt;

    @Column(name = "voided_at")
    private Instant voidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /*
     * mappedBy: InvoiceLine.invoice owns the foreign key; this list is the other view of it.
     * cascade ALL: saving or deleting the invoice saves or deletes its lines.
     * orphanRemoval: a line removed from this list is deleted from the database.
     */
    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNumber")
    private List<InvoiceLine> lines = new ArrayList<>();

    /** For Hibernate only. */
    protected Invoice() {
    }

    /** A new draft: no number yet. */
    public Invoice(Organization organization) {
        this.organization = organization;
        this.status = InvoiceStatus.DRAFT;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    // --- Changing a draft ---

    /** Links the customer and copies the details that are printed on the invoice. */
    public void billTo(Customer customer) {
        this.customer = customer;
        this.customerName = customer.getDisplayName();
        this.customerGstin = customer.getGstin();
        this.billingAddressLine1 = customer.getBillingAddressLine1();
        this.billingAddressLine2 = customer.getBillingAddressLine2();
        this.billingCity = customer.getBillingCity();
        this.billingPostalCode = customer.getBillingPostalCode();
    }

    /** Copies the organization's name and GST details; the GST details decide the tax in replaceLines. */
    public void setSeller(String name, String gstin, String stateCode) {
        this.organizationName = name;
        this.organizationGstin = gstin;
        this.organizationStateCode = stateCode;
    }

    public void setDates(LocalDate invoiceDate, LocalDate dueDate) {
        this.invoiceDate = invoiceDate;
        this.dueDate = dueDate;
    }

    public void setPlaceOfSupply(String placeOfSupply) {
        this.placeOfSupply = placeOfSupply;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    /**
     * Replaces all lines, numbers them 1, 2, 3..., works out each line's GST and the totals.
     * Call setSeller and setPlaceOfSupply first: they decide the tax.
     *   - Seller has no GSTIN: not GST-registered, so every line is charged 0%.
     *   - Place of supply = seller's state: CGST + SGST; otherwise IGST.
     */
    public void replaceLines(List<InvoiceLine> newLines) {
        boolean sameState = placeOfSupply.equals(organizationStateCode);
        lines.clear();
        short number = 1;
        for (InvoiceLine line : newLines) {
            line.attach(this, number++, sameState, isGstRegistered());
            lines.add(line);
        }

        subtotal = sum(lines, InvoiceLine::getAmount);
        cgstAmount = sum(lines, InvoiceLine::getCgstAmount);
        sgstAmount = sum(lines, InvoiceLine::getSgstAmount);
        igstAmount = sum(lines, InvoiceLine::getIgstAmount);
        total = subtotal.add(cgstAmount).add(sgstAmount).add(igstAmount);
    }

    // --- Status changes (the service checks first and gives a clear 409) ---

    /** DRAFT -> ISSUED with its number. From now on the invoice is locked. */
    public void issue(String number, Instant now) {
        if (status != InvoiceStatus.DRAFT) {
            throw new IllegalStateException("Only a draft can be issued, this invoice is " + status);
        }
        this.invoiceNumber = number;
        this.status = InvoiceStatus.ISSUED;
        this.issuedAt = now;
    }

    /** ISSUED -> VOID. Keeps the number and the amounts. ("void" itself is a Java keyword.) */
    public void markVoid(Instant now) {
        if (status != InvoiceStatus.ISSUED) {
            throw new IllegalStateException("Only an issued invoice can be voided, this invoice is " + status);
        }
        this.status = InvoiceStatus.VOID;
        this.voidedAt = now;
    }

    /** Was the seller GST-registered when this invoice was last saved? */
    public boolean isGstRegistered() {
        return organizationGstin != null;
    }

    public boolean isDraft() {
        return status == InvoiceStatus.DRAFT;
    }

    // --- Payments (V10) ---

    /** Issued and not fully paid: the only invoices that can receive money. */
    public boolean canReceivePayment() {
        return status == InvoiceStatus.ISSUED || status == InvoiceStatus.PARTIALLY_PAID;
    }

    public BigDecimal getBalanceDue() {
        return total.subtract(amountPaid);
    }

    /** Adds money from a payment; the status becomes PARTIALLY_PAID or PAID. */
    public void receivePayment(BigDecimal amount) {
        if (!canReceivePayment()) {
            throw new IllegalStateException("Invoice " + invoiceNumber + " is " + status + " and cannot receive money");
        }
        if (amount.signum() <= 0 || amount.compareTo(getBalanceDue()) > 0) {
            throw new IllegalArgumentException("Payment of " + amount + " does not fit the balance due of " + getBalanceDue());
        }
        amountPaid = amountPaid.add(amount);
        statusFromAmountPaid();
    }

    /** Takes back money when a payment is deleted; the status goes back to match. */
    public void reversePayment(BigDecimal amount) {
        if (amount.signum() <= 0 || amount.compareTo(amountPaid) > 0) {
            throw new IllegalArgumentException("Cannot take back " + amount + "; only " + amountPaid + " was paid");
        }
        amountPaid = amountPaid.subtract(amount);
        statusFromAmountPaid();
    }

    /** The same rule as the database check ck_invoices_status_matches_amount_paid. */
    private void statusFromAmountPaid() {
        if (amountPaid.signum() == 0) {
            status = InvoiceStatus.ISSUED;
        } else if (amountPaid.compareTo(total) == 0) {
            status = InvoiceStatus.PAID;
        } else {
            status = InvoiceStatus.PARTIALLY_PAID;
        }
    }

    private static BigDecimal sum(List<InvoiceLine> lines,
            Function<InvoiceLine, BigDecimal> amount) {
        return lines.stream().map(amount).reduce(ZERO, BigDecimal::add);
    }

    // --- Getters ---

    public Long getId() {
        return id;
    }

    public Organization getOrganization() {
        return organization;
    }

    public Customer getCustomer() {
        return customer;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public InvoiceStatus getStatus() {
        return status;
    }

    public LocalDate getInvoiceDate() {
        return invoiceDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getCustomerGstin() {
        return customerGstin;
    }

    public String getBillingAddressLine1() {
        return billingAddressLine1;
    }

    public String getBillingAddressLine2() {
        return billingAddressLine2;
    }

    public String getBillingCity() {
        return billingCity;
    }

    public String getBillingPostalCode() {
        return billingPostalCode;
    }

    public String getOrganizationName() {
        return organizationName;
    }

    public String getOrganizationGstin() {
        return organizationGstin;
    }

    public String getOrganizationStateCode() {
        return organizationStateCode;
    }

    public String getPlaceOfSupply() {
        return placeOfSupply;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getCgstAmount() {
        return cgstAmount;
    }

    public BigDecimal getSgstAmount() {
        return sgstAmount;
    }

    public BigDecimal getIgstAmount() {
        return igstAmount;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public BigDecimal getAmountPaid() {
        return amountPaid;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public Instant getVoidedAt() {
        return voidedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** Read-only view: lines change only through replaceLines. */
    public List<InvoiceLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
