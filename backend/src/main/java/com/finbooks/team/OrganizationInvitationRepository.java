package com.finbooks.team;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

interface OrganizationInvitationRepository extends JpaRepository<OrganizationInvitation, Long> {

    @EntityGraph(attributePaths = "organization")
    Optional<OrganizationInvitation> findByTokenHash(String tokenHash);

    /** Locked, so two people using the same link at once cannot both join with it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from OrganizationInvitation i join fetch i.organization where i.tokenHash = :tokenHash")
    Optional<OrganizationInvitation> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Query("""
            select i from OrganizationInvitation i left join fetch i.invitedBy
            where i.organization.id = :organizationId and i.acceptedAt is null and i.cancelledAt is null
            order by i.createdAt desc, i.id desc""")
    List<OrganizationInvitation> findOpenByOrganizationId(@Param("organizationId") Long organizationId);

    Optional<OrganizationInvitation> findByIdAndOrganizationId(Long id, Long organizationId);

    @Query("""
            select count(i) > 0 from OrganizationInvitation i
            where i.organization.id = :organizationId and i.email = :email
              and i.acceptedAt is null and i.cancelledAt is null""")
    boolean existsOpen(@Param("organizationId") Long organizationId, @Param("email") String email);
}
