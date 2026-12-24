package com.finbooks.security.ratelimit;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limits how often one address may call the public auth endpoints. The per-account lockout
 * (AuthService) stops guessing one person's password; this stops one machine trying many
 * accounts, creating accounts in bulk, or guessing invitation links.
 *
 * The address is request.getRemoteAddr(). In production the host's proxy is in front;
 * server.forward-headers-strategy=framework makes that the client's address from
 * X-Forwarded-For, not the proxy's.
 *
 * Kept in memory: one server instance, and a restart forgetting the counts is acceptable.
 * Several instances would need a shared store (Redis) instead.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)   // after RequestIdFilter, before Spring Security
public class RateLimitFilter extends OncePerRequestFilter {

    /** An endpoint and its allowance per address. */
    record Rule(String name, String method, PathPattern path, int capacity, Duration window) {
        boolean matches(HttpServletRequest request) {
            return method.equals(request.getMethod())
                    && path.matches(org.springframework.http.server.PathContainer.parsePath(request.getRequestURI()));
        }
    }

    /** Beyond this many remembered addresses, start again rather than grow without limit. */
    static final int MAX_ENTRIES = 100_000;

    private static final PathPatternParser PATHS = new PathPatternParser();

    static final List<Rule> RULES = List.of(
            rule("login", "POST", "/api/auth/login", 10, Duration.ofMinutes(1)),
            rule("signup", "POST", "/api/auth/signup", 5, Duration.ofHours(1)),
            rule("refresh", "POST", "/api/auth/refresh", 30, Duration.ofMinutes(1)),
            rule("invitation", "GET", "/api/auth/invitations/{token}", 30, Duration.ofMinutes(1)),
            rule("accept", "POST", "/api/auth/invitations/{token}/accept", 10, Duration.ofMinutes(1)));

    private final Map<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    private final Clock clock;
    private final boolean enabled;

    /**
     * The one Spring uses. The system clock directly, not the Clock bean: a filter is also
     * created in @WebMvcTest slices, which have no Clock bean.
     */
    @Autowired
    public RateLimitFilter(@Value("${finbooks.rate-limit.enabled:true}") boolean enabled) {
        this(Clock.systemUTC(), enabled);
    }

    /** For tests, with a clock they move by hand. */
    RateLimitFilter(Clock clock, boolean enabled) {
        this.clock = clock;
        this.enabled = enabled;
    }

    private static Rule rule(String name, String method, String path, int capacity, Duration window) {
        return new Rule(name, method, PATHS.parse(path), capacity, window);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !request.getRequestURI().startsWith("/api/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        for (Rule rule : RULES) {
            if (rule.matches(request)) {
                long waitMillis = take(rule, request.getRemoteAddr());
                if (waitMillis > 0) {
                    refuse(response, waitMillis);
                    return;
                }
                break;
            }
        }
        chain.doFilter(request, response);
    }

    private long take(Rule rule, String address) {
        long now = clock.millis();
        if (buckets.size() >= MAX_ENTRIES) {
            buckets.clear();
        }
        return buckets.computeIfAbsent(rule.name() + "|" + address,
                key -> new TokenBucket(rule.capacity(), rule.window().toMillis(), now)).tryTake(now);
    }

    /** 429 with Retry-After, in the same problem+json shape as every other error. */
    private static void refuse(HttpServletResponse response, long waitMillis) throws IOException {
        long seconds = Math.max(1, (waitMillis + 999) / 1000);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(seconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("""
                {"title":"Too many requests","status":429,"detail":"Too many attempts from this address. \
                Try again in %d seconds."}""".formatted(seconds));
    }

    /** Every 10 minutes, forget addresses whose allowance is full again. */
    @Scheduled(fixedDelay = 600_000)
    void forgetIdleAddresses() {
        long now = clock.millis();
        buckets.values().removeIf(bucket -> bucket.isFull(now));
    }

    int rememberedAddresses() {
        return buckets.size();
    }
}
