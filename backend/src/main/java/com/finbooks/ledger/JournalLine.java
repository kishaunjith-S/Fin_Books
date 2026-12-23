package com.finbooks.ledger;

import java.math.BigDecimal;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A debit or a credit of one account, inside a journal entry. Never changed (V14). */
@Entity
@Immutable
@Table(name = "journal_lines")
public class JournalLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "journal_entry_id", nullable = false)
    private JournalEntry entry;

    /** Copied from the entry, for the database's composite foreign keys. */
    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "line_number", nullable = false)
    private short lineNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(name = "debit", nullable = false, precision = 15, scale = 2)
    private BigDecimal debit;

    @Column(name = "credit", nullable = false, precision = 15, scale = 2)
    private BigDecimal credit;

    /** For Hibernate only. */
    protected JournalLine() {
    }

    JournalLine(JournalEntry entry, Long organizationId, short lineNumber, Account account, BigDecimal debit,
            BigDecimal credit) {
        this.entry = entry;
        this.organizationId = organizationId;
        this.lineNumber = lineNumber;
        this.account = account;
        this.debit = debit;
        this.credit = credit;
    }

    public short getLineNumber() {
        return lineNumber;
    }

    public Account getAccount() {
        return account;
    }

    public BigDecimal getDebit() {
        return debit;
    }

    public BigDecimal getCredit() {
        return credit;
    }
}
