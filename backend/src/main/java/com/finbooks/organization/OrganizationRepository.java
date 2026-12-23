package com.finbooks.organization;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Database access for organizations.
 *
 * Only an interface: Spring Data creates the implementation at startup.
 * JpaRepository<Organization, Long> already provides findById, save, findAll,
 * deleteById, count, existsById and more.
 */
public interface OrganizationRepository extends JpaRepository<Organization, Long> {

    /**
     * Spring Data builds the SQL from the method name:
     * SELECT count(*) > 0 FROM organizations WHERE gstin = ? AND id <> ?
     * Used to stop two organizations from sharing one GSTIN.
     */
    boolean existsByGstin(String gstin);

    boolean existsByGstinAndIdNot(String gstin, Long id);
}
