package com.finbooks.invoice;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One organization's invoice counter (V7__create_invoice_number_sequences.sql). */
@Entity
@Table(name = "invoice_number_sequences")
public class InvoiceNumberSequence {

    // The organization's id is the key; no @GeneratedValue, it is never generated.
    @Id
    @Column(name = "organization_id")
    private Long organizationId;

    @Column(name = "prefix", nullable = false, length = 10)
    private String prefix;

    @Column(name = "next_number", nullable = false)
    private long nextNumber;

    /** For Hibernate only (rows are created by InvoiceNumberSequenceRepository.createIfMissing). */
    protected InvoiceNumberSequence() {
    }

    /** "INV-" + 6 digits, e.g. INV-000042, then moves the counter on. Call only while the row is locked. */
    String takeNextNumber() {
        String number = prefix + String.format("%06d", nextNumber);
        nextNumber++;
        return number;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public String getPrefix() {
        return prefix;
    }

    public long getNextNumber() {
        return nextNumber;
    }
}
