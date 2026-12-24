package com.finbooks.ledger;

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
import jakarta.persistence.Table;

/** One account of an organization's chart of accounts (V14). */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    private Organization organization;

    @Column(name = "code", nullable = false, length = 10)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10, updatable = false)
    private AccountType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "system_key", length = 20, updatable = false)
    private SystemAccount systemKey;

    /** A plain id, not a relation: the ledger does not depend on the expense module. */
    @Column(name = "expense_category_id", updatable = false)
    private Long expenseCategoryId;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** For Hibernate only. */
    protected Account() {
    }

    private Account(Organization organization, String code, String name, AccountType type) {
        this.organization = organization;
        this.code = code;
        this.name = name;
        this.type = type;
        this.active = true;
    }

    static Account system(Organization organization, SystemAccount key) {
        Account account = new Account(organization, key.getCode(), key.getAccountName(), key.getType());
        account.systemKey = key;
        return account;
    }

    static Account forExpenseCategory(Organization organization, String code, Long categoryId, String name) {
        Account account = new Account(organization, code, name, AccountType.EXPENSE);
        account.expenseCategoryId = categoryId;
        return account;
    }

    /** An account the organization adds itself (a loan, a second bank account, other income, ...). */
    static Account custom(Organization organization, String code, String name, AccountType type) {
        return new Account(organization, code, name, type);
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    void rename(String name) {
        this.name = name;
    }

    void changeCode(String code) {
        this.code = code;
    }

    void setActive(boolean active) {
        this.active = active;
    }

    /** System accounts and category accounts are managed by the app, not edited by hand. */
    public boolean isManagedByApp() {
        return systemKey != null || expenseCategoryId != null;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public AccountType getType() {
        return type;
    }

    public SystemAccount getSystemKey() {
        return systemKey;
    }

    public Long getExpenseCategoryId() {
        return expenseCategoryId;
    }

    public boolean isActive() {
        return active;
    }
}
