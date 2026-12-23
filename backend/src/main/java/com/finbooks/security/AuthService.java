package com.finbooks.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.UnauthorizedException;
import com.finbooks.expense.ExpenseCategoryService;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationService;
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
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final Duration refreshTokenLifetime;
    private final SecureRandom random = new SecureRandom();

    // Checked against when the email is unknown, so an unknown email takes as long to
    // refuse as a wrong password (otherwise response times would reveal which emails exist).
    private final String dummyPasswordHash;

    public AuthService(
            UserRepository userRepository,
            OrganizationMemberRepository memberRepository,
            RefreshTokenRepository refreshTokenRepository,
            OrganizationService organizationService,
            ExpenseCategoryService expenseCategoryService,
            TokenService tokenService,
            PasswordEncoder passwordEncoder,
            Clock clock,
            @Value("${finbooks.auth.refresh-token-days}") long refreshTokenDays) {
        this.userRepository = userRepository;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.organizationService = organizationService;
        this.expenseCategoryService = expenseCategoryService;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.refreshTokenLifetime = Duration.ofDays(refreshTokenDays);
        this.dummyPasswordHash = passwordEncoder.encode(randomToken());
    }

    /** What a successful sign-up, login or refresh returns: the reply body, and the cookie's new value. */
    public record Session(AuthResponse response, String refreshToken) {
    }

    @Transactional
    public Session signup(SignupRequest request) {
        String email = normalizeEmail(request.email());
        if (request.password().trim().equalsIgnoreCase(email)) {
            throw new BadRequestException("The password must not be the same as the email");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists; log in instead");
        }

        Organization organization = organizationService.createOrganization(
                request.organizationName(), request.gstin(), request.stateCode());
        expenseCategoryService.createDefaultCategories(organization);

        User user = userRepository.save(
                new User(email, passwordEncoder.encode(request.password()), request.fullName().trim()));
        OrganizationMember member = memberRepository.save(new OrganizationMember(organization, user, Role.ADMIN));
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

    /** 32 random bytes (256 bits) from a cryptographically secure source, URL-safe text. */
    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * SHA-256, as hex. A fast hash is right here (unlike for passwords): the token is 256
     * random bits, so there is nothing to guess, and it is looked up on every refresh.
     */
    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in Java", e);
        }
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
