package com.finbooks.invoice;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** Database access for invoices (lines are saved and loaded through their invoice). */
public interface InvoiceRepository extends JpaRepository<Invoice, Long>, JpaSpecificationExecutor<Invoice> {

    Optional<Invoice> findByIdAndOrganizationId(Long id, Long organizationId);

    /**
     * Same lookup, but locks the invoice row (SELECT ... FOR UPDATE) for every change.
     * Without it, two "issue" clicks on one draft could both see DRAFT and both take a
     * number; the second would overwrite the first and leave a gap.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id and i.organization.id = :organizationId")
    Optional<Invoice> findForUpdate(@Param("id") Long id, @Param("organizationId") Long organizationId);

    /**
     * Locks several invoices at once, always in id order (ORDER BY happens before FOR UPDATE).
     * Two payments touching invoices 3 and 5 then both lock 3 first: one waits for the other
     * instead of each holding one lock and waiting for the other's (a deadlock).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id in :ids and i.organization.id = :organizationId order by i.id")
    List<Invoice> findAllForUpdate(@Param("ids") Collection<Long> ids, @Param("organizationId") Long organizationId);
}
