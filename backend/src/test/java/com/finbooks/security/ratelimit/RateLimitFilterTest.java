package com.finbooks.security.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    /** A clock the test moves by hand. */
    static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-12-24T10:00:00Z");

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override public Instant instant() { return now; }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }

    private final TestClock clock = new TestClock();
    private final RateLimitFilter filter = new RateLimitFilter(clock, true);

    private MockHttpServletResponse call(String method, String uri, String address) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr(address);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void tenLoginsAMinuteFromOneAddress_thenOneMoreEverySixSeconds() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(call("POST", "/api/auth/login", "203.0.113.5").getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse refused = call("POST", "/api/auth/login", "203.0.113.5");
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("6");
        assertThat(refused.getContentType()).isEqualTo("application/problem+json");
        assertThat(refused.getContentAsString()).contains("\"status\":429").contains("Try again in 6 seconds");

        // Another address is not affected.
        assertThat(call("POST", "/api/auth/login", "198.51.100.7").getStatus()).isEqualTo(200);

        clock.advance(Duration.ofSeconds(5));
        assertThat(call("POST", "/api/auth/login", "203.0.113.5").getStatus()).isEqualTo(429);
        clock.advance(Duration.ofSeconds(1));
        assertThat(call("POST", "/api/auth/login", "203.0.113.5").getStatus()).isEqualTo(200);
        assertThat(call("POST", "/api/auth/login", "203.0.113.5").getStatus()).isEqualTo(429);
    }

    @Test
    void eachEndpointHasItsOwnAllowance_andOtherRequestsAreNeverCounted() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(call("POST", "/api/auth/signup", "203.0.113.5").getStatus()).isEqualTo(200);
        }
        assertThat(call("POST", "/api/auth/signup", "203.0.113.5").getStatus()).isEqualTo(429);
        // Sign-ups used up does not block logging in, or the rest of the API.
        assertThat(call("POST", "/api/auth/login", "203.0.113.5").getStatus()).isEqualTo(200);
        for (int i = 0; i < 50; i++) {
            assertThat(call("GET", "/api/invoices", "203.0.113.5").getStatus()).isEqualTo(200);
            assertThat(call("GET", "/api/auth/me", "203.0.113.5").getStatus()).isEqualTo(200);
        }
        for (int i = 0; i < 10; i++) {
            call("POST", "/api/auth/invitations/abc123/accept", "203.0.113.5");
        }
        assertThat(call("POST", "/api/auth/invitations/other-token/accept", "203.0.113.5").getStatus())
                .isEqualTo(429);   // per address, whichever token is tried
    }

    @Test
    void addressesWhoseAllowanceIsFullAgainAreForgotten() throws Exception {
        call("POST", "/api/auth/login", "203.0.113.5");
        call("POST", "/api/auth/signup", "198.51.100.7");
        assertThat(filter.rememberedAddresses()).isEqualTo(2);

        clock.advance(Duration.ofMinutes(1));
        filter.forgetIdleAddresses();
        assertThat(filter.rememberedAddresses()).isEqualTo(1);   // the sign-up refills over an hour

        clock.advance(Duration.ofHours(1));
        filter.forgetIdleAddresses();
        assertThat(filter.rememberedAddresses()).isZero();
    }

    @Test
    void switchedOffItLetsEverythingThrough() throws Exception {
        RateLimitFilter off = new RateLimitFilter(clock, false);
        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
            MockHttpServletResponse response = new MockHttpServletResponse();
            off.doFilter(request, response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }
}
