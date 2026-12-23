package com.finbooks.invoice;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

interface InvoiceNumberSequenceRepository extends JpaRepository<InvoiceNumberSequence, Long> {

    /**
     * Creates the organization's counter on its first issue. ON CONFLICT DO NOTHING:
     * if the row exists (or another request is creating it right now), do nothing.
     * Plain SQL because JPQL has no "insert if missing".
     */
    @Modifying
    @Query(value = "INSERT INTO invoice_number_sequences (organization_id) VALUES (:organizationId) "
            + "ON CONFLICT (organization_id) DO NOTHING", nativeQuery = true)
    void createIfMissing(@Param("organizationId") Long organizationId);

    /**
     * SELECT ... FOR UPDATE: locks the row until this transaction ends. Another
     * transaction asking for the same row waits here until then.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InvoiceNumberSequence s where s.organizationId = :organizationId")
    Optional<InvoiceNumberSequence> findForUpdate(@Param("organizationId") Long organizationId);
}
