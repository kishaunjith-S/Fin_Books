package com.finbooks.customer;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Database access for customers.
 *
 * Every lookup takes an organizationId: a customer is only ever found inside
 * the organization it belongs to.
 *
 * JpaSpecificationExecutor adds findAll(Specification, Pageable), used for the
 * search/filter list (see CustomerSpecifications).
 */
public interface CustomerRepository extends JpaRepository<Customer, Long>, JpaSpecificationExecutor<Customer> {

    // "OrganizationId" walks the relationship: WHERE c.id = ? AND c.organization.id = ?
    Optional<Customer> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByOrganizationIdAndDisplayNameIgnoreCase(Long organizationId, String displayName);

    boolean existsByOrganizationIdAndDisplayNameIgnoreCaseAndIdNot(Long organizationId, String displayName, Long id);

    boolean existsByOrganizationIdAndGstin(Long organizationId, String gstin);

    boolean existsByOrganizationIdAndGstinAndIdNot(Long organizationId, String gstin, Long id);
}
