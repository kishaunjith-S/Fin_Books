package com.finbooks.security;

import java.time.Duration;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.finbooks.team.InvitationDetails;
import com.finbooks.team.TeamService;

import jakarta.validation.Valid;

/**
 * /api/auth: signup, login, refresh, logout and the invitation links are public (see
 * SecurityConfig), since they are how a user gets a token; me, organizations and
 * switch-organization need one. The refresh token travels only in a cookie that is:
 *   HttpOnly        page scripts cannot read it, so an XSS bug cannot steal it;
 *   Secure          only sent over HTTPS (browsers treat http://localhost as secure);
 *   SameSite=Strict never sent on requests started by another site;
 *   Path=/api/auth  only sent to these endpoints, not with every API call.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String REFRESH_COOKIE = "fb_refresh";
    private static final String COOKIE_PATH = "/api/auth";

    private final AuthService authService;
    private final TeamService teamService;

    public AuthController(AuthService authService, TeamService teamService) {
        this.authService = authService;
        this.teamService = teamService;
    }

    @PostMapping("/signup")
    public ResponseEntity<AuthResponse> signup(@Valid @RequestBody SignupRequest request) {
        return withCookie(HttpStatus.CREATED, authService.signup(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return withCookie(HttpStatus.OK, authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return withCookie(HttpStatus.OK, authService.refresh(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())  // delete it
                .build();
    }

    /** Public: what the invite page shows before joining. Unknown, used or expired links give 404. */
    @GetMapping("/invitations/{token}")
    public InvitationDetails invitation(@PathVariable String token) {
        return teamService.invitationDetails(token);
    }

    /** Public: joins through the link and logs in to that organization. */
    @PostMapping("/invitations/{token}/accept")
    public ResponseEntity<AuthResponse> acceptInvitation(@PathVariable String token,
            @Valid @RequestBody AcceptInvitationRequest request) {
        return withCookie(HttpStatus.OK, authService.acceptInvitation(token, request));
    }

    /** Every organization the logged-in user belongs to, for the switcher. */
    @GetMapping("/organizations")
    public List<MyOrganizationResponse> organizations(@AuthenticationPrincipal Jwt jwt) {
        return authService.organizations(Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/switch-organization")
    public ResponseEntity<AuthResponse> switchOrganization(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SwitchOrganizationRequest request,
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return withCookie(HttpStatus.OK,
                authService.switchOrganization(Long.valueOf(jwt.getSubject()), request.organizationId(), refreshToken));
    }

    /** The logged-in user. @AuthenticationPrincipal hands over the access token Spring Security checked. */
    @GetMapping("/me")
    public CurrentUserResponse me(@AuthenticationPrincipal Jwt jwt) {
        Long organizationId = ((Number) jwt.getClaim(TokenService.ORGANIZATION_CLAIM)).longValue();
        return authService.currentUser(Long.valueOf(jwt.getSubject()), organizationId);
    }

    private ResponseEntity<AuthResponse> withCookie(HttpStatus status, AuthService.Session session) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), authService.refreshTokenLifetime()).toString())
                // Token replies must never be stored by a browser or proxy cache.
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(session.response());
    }

    private static ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
