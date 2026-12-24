package com.finbooks.ledger;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Immutable;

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
import jakarta.persistence.Table;

/**
 * One financial event in the ledger, with its debit and credit lines (V14).
 *
 * @Immutable tells Hibernate never to write UPDATE statements for it; the database refuses
 * them anyway (tr_journal_entries_immutable). A mistake is corrected with a reversing entry.
 */
@Entity
@Immutable
@Table(name = "journal_entries")
public class JournalEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "entry_date", nullable = false)
    private LocalDate entryDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private EntryKind kind;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "description", nullable = false, length = 200)
    private String description;

    @Column(name = "reverses_entry_id")
    private Long reversesEntryId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "entry", cascade = CascadeType.PERSIST)
    @OrderBy("lineNumber")
    @BatchSize(size = 50)
    private List<JournalLine> lines = new ArrayList<>();

    /** For Hibernate only. */
    protected JournalEntry() {
    }

    JournalEntry(Organization organization, LocalDate entryDate, EntryKind kind, Long sourceId, String description,
            Long reversesEntryId) {
        this.organization = organization;
        this.entryDate = entryDate;
        this.kind = kind;
        this.sourceId = sourceId;
        this.description = description.length() > 200 ? description.substring(0, 200) : description;
        this.reversesEntryId = reversesEntryId;
        this.createdAt = Instant.now();
    }

    void addLine(Account account, java.math.BigDecimal debit, java.math.BigDecimal credit) {
        lines.add(new JournalLine(this, organization.getId(), (short) (lines.size() + 1), account, debit, credit));
    }

    public Long getId() {
        return id;
    }

    public LocalDate getEntryDate() {
        return entryDate;
    }

    public EntryKind getKind() {
        return kind;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public String getDescription() {
        return description;
    }

    public Long getReversesEntryId() {
        return reversesEntryId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<JournalLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
