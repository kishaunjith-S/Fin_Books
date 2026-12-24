package com.finbooks.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.common.crypto.SecureTokens;
import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.exception.UnauthorizedException;
import com.finbooks.expense.ExpenseCategoryService;
import com.finbooks.ledger.LedgerService;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationService;
import com.finbooks.team.OrganizationInvitation;
import com.finbooks.team.TeamService;
import com.finbooks.user.OrganizationMember;
import com.finbooks.user.OrganizationMemberRepository;
import com.finbooks.user.Role;
import com.finbooks.user.User;
import com.finbooks.user.UserRepository;

/**
 * Sign-up, login, refresh and logout.
 *
 * A login gives two tokens: a short-lived access token (a JWT, sent with every request)
 * and a long-lived refresh token (a random value in an httpOnly cookie). The refresh token
 * can be used once: each refresh revokes it and hands out a new one ("rotation"). If a
 * revoked one comes back, someone kept a copy, so every session of that user is ended.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    // One message for every login failure: it must not reveal whether the email exists.
    static final String LOGIN_FAILED = "Email or password is incorrect";
    static final String SESSION_ENDED = "Your session has ended; please log in again";

    private final UserRepository userRepository;
    private final OrganizationMemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final OrganizationService organizationService;
    private final ExpenseCategoryService expenseCategoryService;
    private final LedgerService ledgerService;
    private final TeamService teamService;
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final AuditLog auditLog;
    private final Duration refreshTokenLifetime;

    // Checked against when the email is unknown, so an unknown email takes as long to
    // refuse as a wrong password (otherwise response times would reveal which emails exist).
    private final String dummyPasswordHash;

    public AuthService(
            UserRepository userRepository,
            OrganizationMemberRepository memberRepository,
            RefreshTokenRepository refreshTokenRepository,
            OrganizationService organizationService,
            ExpenseCategoryService expenseCategoryService,
            LedgerService ledgerService,
            TeamService teamService,
            TokenService tokenService,
            PasswordEncoder passwordEncoder,
            Clock clock,
            AuditLog auditLog,
            @Value("${finbooks.auth.refresh-token-days}") long refreshTokenDays) {
        this.userRepository = userRepository;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.organizationService = organizationService;
        this.expenseCategoryService = expenseCategoryService;
        this.ledgerService = ledgerService;
        this.teamService = teamService;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.auditLog = auditLog;
        this.refreshTokenLifetime = Duration.ofDays(refreshTokenDays);
        this.dummyPasswordHash = passwordEncoder.encode(randomToken());
    }

    /** What a successful sign-up, login or refresh returns: the reply body, and the cookie's new value. */
    public record Session(AuthResponse response, String refreshToken) {
    }

    @Transactional
    public Session signup(SignupRequest request) {
        String email = normalizeEmail(request.email());
        checkNewPassword(request.password(), email);
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists; log in instead");
        }

        Organization organization = organizationService.createOrganization(
                request.organizationName(), request.gstin(), request.stateCode());
        ledgerService.createDefaultAccounts(organization);
        expenseCategoryService.createDefaultCategories(organization);

        User user = userRepository.save(
                new User(email, passwordEncoder.encode(request.password()), request.fullName().trim()));
        OrganizationMember member = memberRepository.save(new OrganizationMember(organization, user, Role.ADMIN));
        auditLog.recordFor(organization.getId(), user.getId(), AuditAction.ORGANIZATION_CREATED, AuditEntity.ORGANIZATION,
                organization.getId(), user.getFullName() + " (" + email + ") created " + organization.getName());
        user.recordSuccessfulLogin(clock.instant());
        return startSession(member);
    }

    /**
     * noRollbackFor: a wrong password throws, but the failed-attempt count it just raised must
     * still be saved. By default an exception rolls the whole transaction back.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Session login(LoginRequest request) {
        Instant now = clock.instant();
        User user = userRepository.findByEmail(normalizeEmail(request.email())).orElse(null);

        if (user == null) {
            passwordEncoder.matches(request.password(), dummyPasswordHash); // same work as a real check
            throw new UnauthorizedException(LOGIN_FAILED);
        }
        // A locked account gets the same answer, without even checking the password, so
        // guessing cannot continue while it is locked.
        if (user.isLocked(now) || !user.isActive()) {
            throw new UnauthorizedException(LOGIN_FAILED);
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.recordFailedLogin(now);
            throw new UnauthorizedException(LOGIN_FAILED);
        }

        OrganizationMember member = memberRepository.findFirstByUserIdOrderByIdAsc(user.getId())
                .orElseThrow(() -> new UnauthorizedException("This account does not belong to any organization"));
        user.recordSuccessfulLogin(now);
        return startSession(member);
    }

    /** Swaps a refresh token for a new access token and a new refresh token. */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Session refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException(SESSION_ENDED);
        }
        Instant now = clock.instant();
        RefreshToken token = refreshTokenRepository.findByTokenHashForUpdate(hash(rawRefreshToken))
                .orElseThrow(() -> new UnauthorizedException(SESSION_ENDED));

        if (token.isRevoked()) {
            // Already used or logged out, yet here it is again: a copy exists somewhere.
            int ended = refreshTokenRepository.revokeAllForUser(token.getUser().getId(), now);
            log.warn("Reused refresh token for user {}: ended {} active session(s)", token.getUser().getId(), ended);
            throw new UnauthorizedException(SESSION_ENDED);
        }
        if (token.isExpired(now) || !token.getUser().isActive()) {
            throw new UnauthorizedException(SESSION_ENDED);
        }
        // Still a member? (Phase 7b will let admins remove people.)
        OrganizationMember member = memberRepository
                .findByUserIdAndOrganizationId(token.getUser().getId(), token.getOrganization().getId())
                .orElseThrow(() -> new UnauthorizedException(SESSION_ENDED));

        token.revoke(now);
        return startSession(member);
    }

    /** Ends this session. Unknown or already-revoked tokens are ignored: logging out twice is fine. */
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                .filter(token -> !token.isRevoked())
                .ifPresent(token -> token.revoke(clock.instant()));
    }

    /**
     * Joins an organization through an invitation link, then logs in to it.
     * New email: creates the account with the given name and password.
     * Existing account: its password must be given, as at login (wrong ones count towards the lockout).
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Session acceptInvitation(String rawToken, AcceptInvitationRequest request) {
        Instant now = clock.instant();
        OrganizationInvitation invitation = teamService.openInvitationForUpdate(rawToken);
        User user = userRepository.findByEmail(invitation.getEmail()).orElse(null);

        if (user == null) {
            if (request.fullName() == null || request.fullName().isBlank()) {
                throw new BadRequestException("Enter your name");
            }
            checkNewPassword(request.password(), invitation.getEmail());
            user = userRepository.save(new User(invitation.getEmail(), passwordEncoder.encode(request.password()),
                    request.fullName().trim()));
        } else if (user.isLocked(now) || !user.isActive()) {
            throw new UnauthorizedException(LOGIN_FAILED);
        } else if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.recordFailedLogin(now);
            throw new UnauthorizedException("The password is incorrect");
        }

        OrganizationMember member = teamService.accept(invitation, user);
        user.recordSuccessfulLogin(now);
        return startSession(member);
    }

    @Transactional(readOnly = true)
    public List<MyOrganizationResponse> organizations(Long userId) {
        return memberRepository.findByUserIdOrderByIdAsc(userId).stream()
                .map(MyOrganizationResponse::from)
                .toList();
    }

    /**
     * New tokens for another organization of the same user. The refresh token of the session
     * being left is revoked; the reply's cookie replaces it.
     */
    @Transactional
    public Session switchOrganization(Long userId, Long organizationId, String rawRefreshToken) {
        OrganizationMember member = memberRepository.findByUserIdAndOrganizationId(userId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", organizationId));
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                    .filter(token -> !token.isRevoked() && token.getUser().getId().equals(userId))
                    .ifPresent(token -> token.revoke(clock.instant()));
        }
        return startSession(member);
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser(Long userId, Long organizationId) {
        return memberRepository.findByUserIdAndOrganizationId(userId, organizationId)
                .map(CurrentUserResponse::from)
                .orElseThrow(() -> new UnauthorizedException(SESSION_ENDED));
    }

    // --- helpers ---

    private Session startSession(OrganizationMember member) {
        Instant now = clock.instant();
        String rawRefreshToken = randomToken();
        refreshTokenRepository.save(new RefreshToken(member.getUser(), member.getOrganization(),
                hash(rawRefreshToken), now, now.plus(refreshTokenLifetime)));

        String accessToken = tokenService.createAccessToken(
                member.getUser().getId(), member.getOrganization().getId(), member.getRole());
        AuthResponse response = new AuthResponse(accessToken, "Bearer", tokenService.accessTokenSeconds(),
                CurrentUserResponse.from(member));
        return new Session(response, rawRefreshToken);
    }

    Duration refreshTokenLifetime() {
        return refreshTokenLifetime;
    }

    /** Same rules as SignupRequest's annotations, for paths where they cannot be annotations. */
    private static void checkNewPassword(String password, String email) {
        if (password.length() < 12 || password.length() > 64) {
            throw new BadRequestException("The password must be 12 to 64 characters");
        }
        if (password.trim().equalsIgnoreCase(email)) {
            throw new BadRequestException("The password must not be the same as the email");
        }
    }

    private static String randomToken() {
        return SecureTokens.newToken();
    }

    static String hash(String rawToken) {
        return SecureTokens.hash(rawToken);
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
