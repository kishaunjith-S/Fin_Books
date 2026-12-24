package com.finbooks.team;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.common.crypto.SecureTokens;
import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.OrganizationService;
import com.finbooks.user.CurrentUserProvider;
import com.finbooks.user.OrganizationMember;
import com.finbooks.user.OrganizationMemberRepository;
import com.finbooks.user.Role;
import com.finbooks.user.User;
import com.finbooks.user.UserRepository;

/**
 * Who is in the current organization, with which role, and invitations to join it.
 *
 * Who may call what is decided before this class runs (SecurityConfig: team changes are
 * ADMIN only). This class keeps the rules that depend on the data: an organization always
 * keeps at least one admin, and nobody changes their own role.
 */
@Service
public class TeamService {

    static final Duration INVITATION_LIFETIME = Duration.ofDays(7);
    static final String INVALID_LINK =
            "This invitation link is not valid. It may have expired, been used or been cancelled.";

    private final OrganizationMemberRepository memberRepository;
    private final OrganizationInvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final CurrentUserProvider currentUserProvider;
    private final Clock clock;
    private final AuditLog auditLog;

    public TeamService(
            OrganizationMemberRepository memberRepository,
            OrganizationInvitationRepository invitationRepository,
            UserRepository userRepository,
            OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider,
            CurrentUserProvider currentUserProvider,
            Clock clock,
            AuditLog auditLog) {
        this.memberRepository = memberRepository;
        this.invitationRepository = invitationRepository;
        this.userRepository = userRepository;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.currentUserProvider = currentUserProvider;
        this.clock = clock;
        this.auditLog = auditLog;
    }

    // --- members ---

    @Transactional(readOnly = true)
    public List<TeamMemberResponse> listMembers() {
        return memberRepository.findByOrganizationIdOrderByIdAsc(organizationId()).stream()
                .map(TeamMemberResponse::from)
                .toList();
    }

    @Transactional
    public TeamMemberResponse changeRole(Long memberId, Role newRole) {
        // Lock first: two admins demoting each other at the same moment must not both succeed
        // and leave nobody in charge. The second waits here, then sees the first one's change.
        organizationService.lockCurrentOrganization();
        OrganizationMember member = findMember(memberId);

        if (member.getUser().getId().equals(currentUserProvider.getCurrentUserId())) {
            throw new BadRequestException("You cannot change your own role; ask another admin");
        }
        if (member.getRole() == Role.ADMIN && newRole != Role.ADMIN) {
            requireAnotherAdmin();
        }
        Role oldRole = member.getRole();
        member.changeRole(newRole);
        if (oldRole != newRole) {
            auditLog.record(AuditAction.MEMBER_ROLE_CHANGED, AuditEntity.MEMBER, member.getId(), "Changed "
                    + who(member.getUser()) + " from " + label(oldRole) + " to " + label(newRole));
        }
        return TeamMemberResponse.from(member);
    }

    /**
     * Takes someone out of the organization. Their very next request is refused: every request
     * checks membership (SecurityConfig), and so does refreshing a token.
     */
    @Transactional
    public void removeMember(Long memberId) {
        organizationService.lockCurrentOrganization();
        OrganizationMember member = findMember(memberId);
        if (member.getRole() == Role.ADMIN) {
            requireAnotherAdmin();
        }
        auditLog.record(AuditAction.MEMBER_REMOVED, AuditEntity.MEMBER, member.getId(),
                "Removed " + who(member.getUser()) + " (" + label(member.getRole()) + ") from the organization");
        memberRepository.delete(member);
    }

    // --- invitations (admin side) ---

    @Transactional(readOnly = true)
    public List<InvitationResponse> listInvitations() {
        Instant now = clock.instant();
        return invitationRepository.findOpenByOrganizationId(organizationId()).stream()
                .map(invitation -> InvitationResponse.from(invitation, now, null))
                .toList();
    }

    /** Returns the invitation with its token: the only time the link can be shown. */
    @Transactional
    public InvitationResponse invite(InvitationRequest request) {
        Long organizationId = organizationId();
        String email = normalizeEmail(request.email());
        if (memberRepository.existsByOrganizationIdAndUserEmail(organizationId, email)) {
            throw new ConflictException(email + " is already a member of this organization");
        }
        if (invitationRepository.existsOpen(organizationId, email)) {
            throw new ConflictException(email + " already has an open invitation; make a new link for it instead");
        }

        Instant now = clock.instant();
        String token = SecureTokens.newToken();
        User inviter = userRepository.getReferenceById(currentUserProvider.getCurrentUserId());
        OrganizationInvitation invitation = invitationRepository.save(new OrganizationInvitation(
                organizationService.getCurrentOrganizationReference(), email, request.role(), inviter,
                SecureTokens.hash(token), now, now.plus(INVITATION_LIFETIME)));
        auditLog.record(AuditAction.MEMBER_INVITED, AuditEntity.INVITATION, invitation.getId(),
                "Invited " + email + " as " + label(request.role()));
        return InvitationResponse.from(invitation, now, token);
    }

    /** A lost or expired link: makes a new one. The old link stops working. */
    @Transactional
    public InvitationResponse newLink(Long invitationId) {
        OrganizationInvitation invitation = findOpenInvitation(invitationId);
        Instant now = clock.instant();
        String token = SecureTokens.newToken();
        invitation.renew(SecureTokens.hash(token), now.plus(INVITATION_LIFETIME));
        return InvitationResponse.from(invitation, now, token);
    }

    @Transactional
    public void cancelInvitation(Long invitationId) {
        OrganizationInvitation invitation = findOpenInvitation(invitationId);
        invitation.cancel(clock.instant());
        auditLog.record(AuditAction.INVITATION_CANCELLED, AuditEntity.INVITATION, invitation.getId(),
                "Cancelled the invitation for " + invitation.getEmail());
    }

    // --- invitations (invited person's side; public endpoints in AuthController) ---

    @Transactional(readOnly = true)
    public InvitationDetails invitationDetails(String rawToken) {
        OrganizationInvitation invitation = invitationRepository.findByTokenHash(SecureTokens.hash(rawToken))
                .filter(this::usable)
                .orElseThrow(() -> new ResourceNotFoundException(INVALID_LINK));
        return new InvitationDetails(invitation.getOrganization().getName(), invitation.getEmail(),
                invitation.getRole(), userRepository.existsByEmail(invitation.getEmail()), invitation.getExpiresAt());
    }

    /**
     * Step 1 of joining (AuthService): the invitation behind a link, locked until the
     * caller's transaction ends, so the same link cannot be used twice at once.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public OrganizationInvitation openInvitationForUpdate(String rawToken) {
        return invitationRepository.findByTokenHashForUpdate(SecureTokens.hash(rawToken))
                .filter(this::usable)
                .orElseThrow(() -> new ResourceNotFoundException(INVALID_LINK));
    }

    /** Step 2 of joining: the user (new or existing, already checked by AuthService) becomes a member. */
    @Transactional(propagation = Propagation.MANDATORY)
    public OrganizationMember accept(OrganizationInvitation invitation, User user) {
        invitation.accept(clock.instant());
        Long organizationId = invitation.getOrganization().getId();
        // Already a member (for example added by a second invitation)? Keep the role they have.
        return memberRepository.findByUserIdAndOrganizationId(user.getId(), organizationId)
                .orElseGet(() -> {
                    OrganizationMember member = memberRepository.save(
                            new OrganizationMember(invitation.getOrganization(), user, invitation.getRole()));
                    // Nobody is logged in to this organization yet, so it is named here.
                    auditLog.recordFor(organizationId, user.getId(), AuditAction.MEMBER_JOINED, AuditEntity.MEMBER,
                            member.getId(), who(user) + " joined as " + label(invitation.getRole()));
                    return member;
                });
    }

    // --- helpers ---

    /** "Asha Rao (asha@example.com)", for the audit log. */
    private static String who(User user) {
        return user.getFullName() + " (" + user.getEmail() + ")";
    }

    /** ACCOUNTANT -> "Accountant". */
    private static String label(Role role) {
        String name = role.name();
        return name.charAt(0) + name.substring(1).toLowerCase(java.util.Locale.ROOT);
    }

    private boolean usable(OrganizationInvitation invitation) {
        return invitation.isOpen() && !invitation.isExpired(clock.instant());
    }

    private void requireAnotherAdmin() {
        if (memberRepository.countByOrganizationIdAndRole(organizationId(), Role.ADMIN) <= 1) {
            throw new ConflictException("An organization needs at least one admin; make someone else an admin first");
        }
    }

    private OrganizationMember findMember(Long memberId) {
        return memberRepository.findByIdAndOrganizationId(memberId, organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Team member", memberId));
    }

    private OrganizationInvitation findOpenInvitation(Long invitationId) {
        return invitationRepository.findByIdAndOrganizationId(invitationId, organizationId())
                .filter(OrganizationInvitation::isOpen)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation", invitationId));
    }

    private Long organizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
