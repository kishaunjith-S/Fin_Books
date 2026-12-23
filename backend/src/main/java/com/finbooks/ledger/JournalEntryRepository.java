package com.finbooks.ledger;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, Long> {

    /**
     * The entry of this kind for this record that no other entry reverses yet (an expense
     * edited twice has two entries, the older one reversed).
     */
    @Query("""
            SELECT e FROM JournalEntry e
            WHERE e.organization.id = ?1 AND e.kind = ?2 AND e.sourceId = ?3
              AND NOT EXISTS (SELECT r FROM JournalEntry r WHERE r.reversesEntryId = e.id)""")
    Optional<JournalEntry> findOpenEntry(Long organizationId, EntryKind kind, Long sourceId);
}
