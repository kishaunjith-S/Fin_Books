package com.finbooks.security;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.Objects;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Who may call what, and how access tokens are made and checked.
 *
 * Every request passes through Spring Security's filter chain before reaching a controller.
 * BearerTokenAuthenticationFilter reads "Authorization: Bearer <token>", checks the signature
 * and expiry (JwtDecoder below), and puts the user in the SecurityContext for this request.
 * Without a valid token, any /api/** URL except the public ones below answers 401.
 */
@Configuration
public class SecurityConfig {

    static final String ISSUER = "fin-books";
    private static final int MIN_SECRET_BYTES = 32;   // HS256 needs a key of at least 256 bits

    /** URLs anyone may call: they are how you get a token in the first place. */
    private static final String[] PUBLIC_URLS = {
        "/api/health", "/api/auth/signup", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout", "/error",
    };

    /**
     * Only this address, for everything. The React build has no inline scripts or styles
     * (React's style={{...}} goes through the DOM, which a policy does not block); data: is for
     * small images the build may inline; frame-ancestors 'none' stops other sites framing us.
     */
    static final String CONTENT_SECURITY_POLICY = String.join("; ",
            "default-src 'self'",
            "script-src 'self'",
            "style-src 'self'",
            "img-src 'self' data:",
            "font-src 'self'",
            "connect-src 'self'",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    /**
     * The policy above, plus the Sentry address the browser may send error reports to when
     * Sentry is on (ADR 018). Only that one host is added, and only to connect-src: the page
     * still loads scripts from this address alone. A DSN that does not parse adds nothing.
     */
    static String contentSecurityPolicy(String sentryDsn) {
        if (sentryDsn == null || sentryDsn.isBlank()) {
            return CONTENT_SECURITY_POLICY;
        }
        try {
            URI dsn = URI.create(sentryDsn.trim());
            String host = dsn.getHost();
            if (!"https".equals(dsn.getScheme()) || host == null || !host.matches("[A-Za-z0-9.-]+")) {
                return CONTENT_SECURITY_POLICY;
            }
            return CONTENT_SECURITY_POLICY.replace("connect-src 'self'", "connect-src 'self' https://" + host);
        } catch (IllegalArgumentException notAUri) {
            return CONTENT_SECURITY_POLICY;
        }
    }

    /**
     * Who may call what, checked top to bottom; the first matching line decides.
     *
     *   public URLs and invitation links    anyone
     *   other /api/auth/** (me, switch)     any logged-in member
     *   /api/team/invitations/**            ADMIN (lists emails and makes links)
     *   /api/audit-events                   ADMIN (who did what, across the organization)
     *   any other GET                       any member, VIEWER included
     *   /api/team/**, /api/organization     ADMIN (changes to the team and settings)
     *   any other /api/** change            ADMIN or ACCOUNTANT
     *   /actuator/health/**                 anyone (the host's health checks; no details)
     *   any other GET outside /api          anyone: the React app's files (FrontendConfig)
     *   anything else                       refused
     *
     * A new endpoint is covered automatically, by the strictest line that matches it. The role
     * comes from the database on every request (MembershipCheck).
     * RoleRulesTest walks every endpoint in the app against this table.
     */

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, MembershipCheck membershipCheck,
            @Value("${sentry.dsn:}") String sentryDsn) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_URLS).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/invitations/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/invitations/*/accept").permitAll()
                        .requestMatchers("/api/auth/**").authenticated()
                        .requestMatchers("/api/team/invitations", "/api/team/invitations/**").hasRole("ADMIN")
                        .requestMatchers("/api/audit-events", "/api/audit-events/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/**").authenticated()
                        .requestMatchers("/api/team/**", "/api/organization").hasRole("ADMIN")
                        .requestMatchers("/api/**").hasAnyRole("ADMIN", "ACCOUNTANT")
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/**").denyAll()
                        // Every /api URL was decided above, so this only reaches the app's pages and files.
                        .requestMatchers(HttpMethod.GET, "/**").permitAll()
                        .anyRequest().denyAll())
                // No server-side session: each request proves itself with its token.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF tricks a browser into sending its cookies to another site's form. The API
                // is authorised by the Authorization header, which a browser never adds on its own.
                // The one cookie (the refresh token) is SameSite=Strict and only sent to
                // /api/auth, so a request started by another site never carries it.
                .csrf(AbstractHttpConfigurer::disable)
                .headers(headers -> headers
                        // The browser runs only scripts, styles, images and requests from this
                        // address: injected <script> tags, inline handlers and calls to other
                        // sites are refused even if some text slipped through unescaped.
                        .contentSecurityPolicy(csp -> csp.policyDirectives(contentSecurityPolicy(sentryDsn)))
                        // HTTPS only for a year once seen over HTTPS. Spring sends it only on
                        // secure requests; behind the host's proxy, X-Forwarded-Proto says so.
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
                        // Invitation links carry their token in the URL: never pass it on.
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
                        .permissionsPolicyHeader(permissions -> permissions
                                .policy("camera=(), microphone=(), geolocation=(), payment=()")))
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(membershipCheck::authenticate))
                        .authenticationEntryPoint(unauthorized())
                        .accessDeniedHandler(forbidden()))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthorized())
                        .accessDeniedHandler(forbidden()));
        return http.build();
    }

    /** The signing key, from finbooks.jwt.secret (JWT_SECRET). The app refuses to start without one. */
    @Bean
    SecretKey jwtSigningKey(@Value("${finbooks.jwt.secret}") String secret) {
        if (secret == null || secret.isBlank() || secret.equals("change-me")) {
            throw new IllegalStateException(
                    "JWT_SECRET is not set. Add a random Base64 value to backend/.env (see README: Running the backend).");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(secret.trim());
        } catch (IllegalArgumentException e) {
            bytes = secret.trim().getBytes(StandardCharsets.UTF_8);
        }
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET is too short: it must hold at least 32 random bytes.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
    }

    /**
     * Accepts a token only if: signed with our key (HS256), not expired, issued by us, and
     * naming an organization. Anything else (tampered, foreign, expired) is a 401.
     */
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSigningKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(ISSUER),
                new JwtClaimValidator<Object>(TokenService.ORGANIZATION_CLAIM, Objects::nonNull)));
        return decoder;
    }

    /**
     * Hashes passwords. "Delegating": hashes are stored as "{bcrypt}$2a$10$...", so a stronger
     * algorithm can be added later while old hashes keep working.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** The time source; tests pass a fixed clock instead. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    // --- errors in the same Problem Details shape as every other error ---

    private static AuthenticationEntryPoint unauthorized() {
        return (request, response, exception) -> {
            response.setHeader("WWW-Authenticate", "Bearer");
            writeProblem(response, HttpStatus.UNAUTHORIZED, "Unauthorized", "Log in to continue.");
        };
    }

    private static AccessDeniedHandler forbidden() {
        return (request, response, exception) ->
                writeProblem(response, HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to do this.");
    }

    /** Fixed texts only (nothing from the request), so plain string building is safe here. */
    private static void writeProblem(HttpServletResponse response, HttpStatus status, String title, String detail)
            throws java.io.IOException {
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"title\":\"" + title + "\",\"status\":" + status.value()
                + ",\"detail\":\"" + detail + "\"}");
    }
}
