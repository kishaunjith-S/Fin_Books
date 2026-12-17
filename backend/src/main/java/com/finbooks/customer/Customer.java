package com.finbooks.customer;

import java.time.Instant;

import com.finbooks.organization.Organization;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** JPA entity mapped to the "customers" table (V3__create_customers.sql). */
@Entity
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Many customers belong to one organization. LAZY: the organization row is not
    // loaded unless someone calls getOrganization().getName() etc.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    private Organization organization;

    // Store the enum's name ('BUSINESS'), not its position (0), so reordering
    // the enum can never change the meaning of existing rows.
    @Enumerated(EnumType.STRING)
    @Column(name = "customer_type", nullable = false, length = 10)
    private CustomerType customerType;

    @Column(name = "display_name", nullable = false, length = 150)
    private String displayName;

    @Column(name = "company_name", length = 150)
    private String companyName;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "gstin", length = 15)
    private String gstin;

    @Column(name = "state_code", nullable = false, length = 2)
    private String stateCode;

    @Column(name = "billing_address_line1", length = 200)
    private String billingAddressLine1;

    @Column(name = "billing_address_line2", length = 200)
    private String billingAddressLine2;

    @Column(name = "billing_city", length = 100)
    private String billingCity;

    @Column(name = "billing_postal_code", length = 6)
    private String billingPostalCode;

    @Column(name = "payment_terms_days", nullable = false)
    private short paymentTermsDays;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** For Hibernate only. */
    protected Customer() {
    }

    /** A new, active customer. The caller fills in the details with the setters. */
    public Customer(Organization organization) {
        this.organization = organization;
        this.active = true;
    }

    // --- JPA lifecycle callbacks: Hibernate calls these just before INSERT / UPDATE ---

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    // --- Status changes: named methods, because they are business actions ---

    public void deactivate() {
        this.active = false;
    }

    public void activate() {
        this.active = true;
    }

    // --- Getters ---

    public Long getId() {
        return id;
    }

    public Organization getOrganization() {
        return organization;
    }

    public CustomerType getCustomerType() {
        return customerType;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCompanyName() {
        return companyName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getGstin() {
        return gstin;
    }

    public String getStateCode() {
        return stateCode;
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

    public short getPaymentTermsDays() {
        return paymentTermsDays;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    // --- Setters for the editable details only (no setId, setOrganization, setActive, timestamps) ---

    public void setCustomerType(CustomerType customerType) {
        this.customerType = customerType;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public void setGstin(String gstin) {
        this.gstin = gstin;
    }

    public void setStateCode(String stateCode) {
        this.stateCode = stateCode;
    }

    public void setBillingAddressLine1(String billingAddressLine1) {
        this.billingAddressLine1 = billingAddressLine1;
    }

    public void setBillingAddressLine2(String billingAddressLine2) {
        this.billingAddressLine2 = billingAddressLine2;
    }

    public void setBillingCity(String billingCity) {
        this.billingCity = billingCity;
    }

    public void setBillingPostalCode(String billingPostalCode) {
        this.billingPostalCode = billingPostalCode;
    }

    public void setPaymentTermsDays(short paymentTermsDays) {
        this.paymentTermsDays = paymentTermsDays;
    }
}
