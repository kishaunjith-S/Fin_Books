package com.finbooks.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, Long> {

    /**
     * The organization a user logs in to: their first membership. The organization is loaded
     * too: its name goes in the reply.
     */
    @EntityGraph(attributePaths = "organization")
    Optional<OrganizationMember> findFirstByUserIdOrderByIdAsc(Long userId);

    @EntityGraph(attributePaths = {"organization", "user"})
    Optional<OrganizationMember> findByUserIdAndOrganizationId(Long userId, Long organizationId);

    /**
     * Runs on EVERY authenticated request: the caller's role in the token's organization, or
     * nothing if they were removed or deactivated. Only the role is selected, through the
     * unique (organization_id, user_id) index, so it costs about a millisecond.
     */
    @Query("""
            select m.role from OrganizationMember m
            where m.user.id = :userId and m.organization.id = :organizationId and m.user.active = true""")
    Optional<Role> findActiveRole(@Param("userId") Long userId, @Param("organizationId") Long organizationId);

    /** Every organization a user belongs to, oldest membership first (for the switcher). */
    @EntityGraph(attributePaths = "organization")
    List<OrganizationMember> findByUserIdOrderByIdAsc(Long userId);

    @EntityGraph(attributePaths = "user")
    List<OrganizationMember> findByOrganizationIdOrderByIdAsc(Long organizationId);

    @EntityGraph(attributePaths = "user")
    Optional<OrganizationMember> findByIdAndOrganizationId(Long id, Long organizationId);

    long countByOrganizationIdAndRole(Long organizationId, Role role);

    boolean existsByOrganizationIdAndUserEmail(Long organizationId, String email);
}
