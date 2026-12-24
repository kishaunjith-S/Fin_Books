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
 * The setting render.yaml adds on Render. Render's onrender.com addresses sit behind Cloudflare,
 * whose edge servers change from request to request; X-Forwarded-For names those servers (and
 * whatever the visitor made up), so the rate limit saw a new "visitor" every time. Cloudflare puts
 * the real visitor in CF-Connecting-IP and overwrites any value the visitor sent, so the app reads
 * that header instead. This test is the proxy: it connects from 127.0.0.1, which Tomcat trusts.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.remote-ip-header=CF-Connecting-IP",
        "finbooks.rate-limit.enabled=true"})
class CloudflareClientAddressTest {

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> wrongLogin(String visitor, String forwardedFor) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("CF-Connecting-IP", visitor)
                .header("X-Forwarded-For", forwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"email": "nobody-%s@example.com", "password": "not the password"}
                        """.formatted(UUID.randomUUID())))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void oneVisitorIsCountedOnce_whicheverCloudflareServerCarriesTheRequest() throws Exception {
        // A different edge server (and a different made-up address) on every request.
        for (int i = 1; i <= 10; i++) {
            assertThat(wrongLogin("203.0.113.5", "198.18.0." + i + ", 162.158.1." + i).statusCode()).isEqualTo(401);
        }
        assertThat(wrongLogin("203.0.113.5", "198.18.0.99, 162.158.1.99").statusCode()).isEqualTo(429);

        // Another visitor arriving through the same edge server is not affected.
        assertThat(wrongLogin("198.51.100.7", "162.158.1.99").statusCode()).isEqualTo(401);
    }
}
