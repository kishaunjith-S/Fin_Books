package com.finbooks.organization;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * JPA entity mapped to the "organizations" table (created by V1__create_organizations.sql).
 *
 * Entities are internal to the backend: controllers never return them.
 * OrganizationResponse is what leaves the server.
 */
@Entity
@Table(name = "organizations")
public class Organization {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "gstin", length = 15)
    private String gstin;

    @Column(name = "state_code", nullable = false, length = 2)
    private String stateCode;

    // Not editable after creation: changing the currency would corrupt existing amounts.
    @Column(name = "currency_code", nullable = false, length = 3, updatable = false)
    private String currencyCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Required by JPA: Hibernate creates an empty object with this constructor and
     * then fills the fields from the database row. "protected" so our own code
     * cannot create a half-empty Organization by accident.
     */
    protected Organization() {
    }

    /** Creates a new organization with every required value. */
    public Organization(String name, String gstin, String stateCode, String currencyCode) {
        this.name = name;
        this.gstin = gstin;
        this.stateCode = stateCode;
        this.currencyCode = currencyCode;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * The only way to change an organization's profile. One method instead of three
     * setters keeps the rule "every edit refreshes updatedAt" in one place.
     */
    public void updateProfile(String name, String gstin, String stateCode) {
        this.name = name;
        this.gstin = gstin;
        this.stateCode = stateCode;
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getGstin() {
        return gstin;
    }

    public String getStateCode() {
        return stateCode;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
