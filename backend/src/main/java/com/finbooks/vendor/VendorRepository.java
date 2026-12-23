package com.finbooks.vendor;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Database access for vendors. Every lookup takes an organizationId, so a vendor
 * is only ever found inside the organization it belongs to.
 */
public interface VendorRepository extends JpaRepository<Vendor, Long>, JpaSpecificationExecutor<Vendor> {

    Optional<Vendor> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByOrganizationIdAndDisplayNameIgnoreCase(Long organizationId, String displayName);

    boolean existsByOrganizationIdAndDisplayNameIgnoreCaseAndIdNot(Long organizationId, String displayName, Long id);

    boolean existsByOrganizationIdAndGstin(Long organizationId, String gstin);

    boolean existsByOrganizationIdAndGstinAndIdNot(Long organizationId, String gstin, Long id);
}
