package com.finbooks.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, Long> {

    /**
     * The organization a user logs in to: their first membership. (Choosing between several
     * organizations is left for later.) The organization is loaded too: its name goes in the reply.
     */
    @EntityGraph(attributePaths = "organization")
    Optional<OrganizationMember> findFirstByUserIdOrderByIdAsc(Long userId);

    @EntityGraph(attributePaths = {"organization", "user"})
    Optional<OrganizationMember> findByUserIdAndOrganizationId(Long userId, Long organizationId);
}
