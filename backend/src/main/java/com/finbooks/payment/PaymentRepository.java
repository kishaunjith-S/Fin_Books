package com.finbooks.payment;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment> {

    /**
     * The list shows each payment's customer name. @EntityGraph loads the customers in the
     * same query (a join), instead of one extra query per row when each name is read (N+1).
     */
    @Override
    @EntityGraph(attributePaths = "customer")
    Page<Payment> findAll(Specification<Payment> spec, Pageable pageable);

    Optional<Payment> findByIdAndOrganizationId(Long id, Long organizationId);

    /** Locks the payment row, so the same payment cannot be deleted twice at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id and p.organization.id = :organizationId")
    Optional<Payment> findForUpdate(@Param("id") Long id, @Param("organizationId") Long organizationId);

    /** The shares paid to one invoice, oldest payment first, with their payments (join fetch). */
    @Query("""
            select a from PaymentAllocation a join fetch a.payment p
            where a.invoice.id = :invoiceId and p.organization.id = :organizationId
            order by p.paymentDate, p.id""")
    List<PaymentAllocation> findAllocationsForInvoice(
            @Param("invoiceId") Long invoiceId, @Param("organizationId") Long organizationId);
}
