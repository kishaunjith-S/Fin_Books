package com.finbooks.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * A real Tomcat on a random port with the production proxy setting, so Tomcat's own
 * RemoteIpValve runs (MockMvc would skip it). This test is the "host's proxy": it connects
 * from 127.0.0.1, a private address the valve trusts.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "server.forward-headers-strategy=native",
        "finbooks.rate-limit.enabled=true"})
class ProxyAndHeadersTest {

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder get(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpResponse<String> wrongLogin(String forwardedFor) throws Exception {
        return send(get("/api/auth/login")
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", forwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"email": "nobody-%s@example.com", "password": "not the password"}
                        """.formatted(UUID.randomUUID()))));
    }

    @Test
    void everyResponseCarriesTheBrowserSecurityHeaders() throws Exception {
        HttpResponse<String> response = send(get("/api/health"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Security-Policy")).hasValue(SecurityConfig.CONTENT_SECURITY_POLICY);
        assertThat(SecurityConfig.CONTENT_SECURITY_POLICY)
                .contains("script-src 'self'").contains("frame-ancestors 'none'").doesNotContain("unsafe");
        assertThat(response.headers().firstValue("Referrer-Policy")).hasValue("no-referrer");
        assertThat(response.headers().firstValue("Permissions-Policy")).hasValueSatisfying(v -> assertThat(v).contains("camera=()"));
        assertThat(response.headers().firstValue("X-Frame-Options")).hasValue("DENY");
        // Plain HTTP: telling the browser "HTTPS only" here would mean nothing.
        assertThat(response.headers().firstValue("Strict-Transport-Security")).isEmpty();
        // The temporary address probe stays off unless switched on.
        assertThat(response.headers().firstValue("X-Debug-Client")).isEmpty();
    }

    @Test
    void behindTheHostsHttpsProxyHstsIsSent() throws Exception {
        HttpResponse<String> response = send(get("/api/health").header("X-Forwarded-Proto", "https"));

        assertThat(response.headers().firstValue("Strict-Transport-Security"))
                .hasValue("max-age=31536000 ; includeSubDomains");
    }

    @Test
    void theRateLimitCountsTheRealClient_notAnAddressTheClientMadeUp() throws Exception {
        // The client sends a different fake address each time; the proxy appends the real one.
        for (int i = 1; i <= 10; i++) {
            assertThat(wrongLogin("10.9.9." + i + ", 203.0.113.5").statusCode()).isEqualTo(401);
        }
        HttpResponse<String> refused = wrongLogin("10.9.9.99, 203.0.113.5");
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.headers().firstValue("Retry-After")).isPresent();
        assertThat(refused.headers().firstValue("X-Request-Id")).isPresent();   // RequestIdFilter ran first
        assertThat(refused.headers().firstValue("Content-Security-Policy")).isEmpty();  // refused before Security
        assertThat(refused.body()).contains("\"title\":\"Too many requests\"");

        // Someone else behind the same proxy is not affected; nor is the rest of the API.
        assertThat(wrongLogin("198.51.100.7").statusCode()).isEqualTo(401);
        assertThat(send(get("/api/health").header("X-Forwarded-For", "203.0.113.5")).statusCode()).isEqualTo(200);
    }
}
