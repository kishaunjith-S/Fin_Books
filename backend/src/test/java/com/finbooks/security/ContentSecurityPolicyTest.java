package com.finbooks.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** The browser policy with and without Sentry (ADR 018). */
class ContentSecurityPolicyTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "not a dsn", "http://key@o1.ingest.sentry.io/2",
            "https://key@exa mple.com/2", "https://key@evil.com;script-src *@x/1"})
    void withoutAUsableSentryDsnThePolicyIsUnchanged(String dsn) {
        assertThat(SecurityConfig.contentSecurityPolicy(dsn)).isEqualTo(SecurityConfig.CONTENT_SECURITY_POLICY);
    }

    @Test
    void withSentryOnTheBrowserMaySendReportsToThatHostOnly() {
        String policy = SecurityConfig.contentSecurityPolicy("https://abc123@o4501.ingest.us.sentry.io/4502");

        assertThat(policy).contains("connect-src 'self' https://o4501.ingest.us.sentry.io;")
                .contains("script-src 'self';")
                .doesNotContain("abc123")
                .doesNotContain("unsafe");
    }
}
