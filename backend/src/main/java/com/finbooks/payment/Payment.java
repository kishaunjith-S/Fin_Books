package com.finbooks.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.finbooks.common.payment.PaymentMode;
import com.finbooks.customer.Customer;
import com.finbooks.invoice.Invoice;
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
import jakarta.persistence.Table;

/**
 * JPA entity mapped to the "payments" table (V10__create_payments.sql).
 *
 * A payment never changes after it is saved: there are no setters, and every column is
 * updatable = false. To correct one, delete it and record it again.
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    @Column(name = "payment_date", nullable = false, updatable = false)
    private LocalDate paymentDate;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 15, updatable = false)
    private PaymentMode mode;

    @Column(name = "reference", length = 50, updatable = false)
    private String reference;

    @Column(name = "notes", length = 500, updatable = false)
    private String notes;

    // cascade ALL: saving or deleting the payment saves or deletes its split.
    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<PaymentAllocation> allocations = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Payment() {
        // for JPA
    }

    public Payment(Organization organization, Customer customer, LocalDate paymentDate, BigDecimal amount,
            PaymentMode mode, String reference, String notes) {
        this.organization = organization;
        this.customer = customer;
        this.paymentDate = paymentDate;
        this.amount = amount;
        this.mode = mode;
        this.reference = reference;
        this.notes = notes;
    }

    /** Records that `amount` of this payment went to `invoice`. */
    public void allocate(Invoice invoice, BigDecimal amount) {
        allocations.add(new PaymentAllocation(this, invoice, amount));
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Customer getCustomer() {
        return customer;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public PaymentMode getMode() {
        return mode;
    }

    public String getReference() {
        return reference;
    }

    public String getNotes() {
        return notes;
    }

    public List<PaymentAllocation> getAllocations() {
        return Collections.unmodifiableList(allocations);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
