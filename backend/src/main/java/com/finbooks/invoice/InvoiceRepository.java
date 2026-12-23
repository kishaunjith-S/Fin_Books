package com.finbooks.invoice;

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
}
