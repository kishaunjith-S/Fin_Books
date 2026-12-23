package com.finbooks.team;

import java.time.Instant;

import com.finbooks.user.OrganizationMember;
import com.finbooks.user.Role;

/** One row of the team list. id is the membership's id, used by the change-role and remove URLs. */
public record TeamMemberResponse(Long id, Long userId, String fullName, String email, Role role, Instant joinedAt) {

    static TeamMemberResponse from(OrganizationMember member) {
        return new TeamMemberResponse(member.getId(), member.getUser().getId(), member.getUser().getFullName(),
                member.getUser().getEmail(), member.getRole(), member.getCreatedAt());
    }
}
