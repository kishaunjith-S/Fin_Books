package com.finbooks.organization;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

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

    /**
     * SELECT ... FOR UPDATE on the organization row. Changes that must see a stable list of
     * members (keeping at least one admin) lock it first, so two of them run one after the other.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Organization o where o.id = :id")
    Optional<Organization> findByIdForUpdate(@Param("id") Long id);

    boolean existsByGstinAndIdNot(String gstin, Long id);
}
