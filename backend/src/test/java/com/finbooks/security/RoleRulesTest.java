package com.finbooks.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * The role matrix: EVERY endpoint in the app (found by asking Spring MVC, not listed by hand)
 * is called as an ADMIN, an ACCOUNTANT and a VIEWER, and the answer must match the rules
 * below: refused with 403, or let through (any status but 401/403: an unknown id gives 404,
 * an empty body 400). A new endpoint is checked without anyone remembering to add it here.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RoleRulesTest {

    /** Called without a token by design; covered by AuthFlowTest and TeamFlowTest. */
    private static final Set<String> PUBLIC = Set.of("/api/health", "/api/auth/signup", "/api/auth/login",
            "/api/auth/refresh", "/api/auth/logout", "/api/auth/invitations/{token}",
            "/api/auth/invitations/{token}/accept");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    private TestAccounts accounts;

    @AfterEach
    void cleanUp() {
        accounts.cleanUp();
    }

    /** The rules, written out a second time on purpose: this is the specification. */
    private static boolean allowed(String role, RequestMethod method, String path) {
        if (path.startsWith("/api/auth/")) {
            return true;                                   // me, organizations, switch: any member
        }
        if (path.startsWith("/api/team/invitations")) {
            return role.equals("ADMIN");                   // lists emails, makes links
        }
        if (path.startsWith("/api/audit-events")) {
            return role.equals("ADMIN");                   // who did what
        }
        if (method == RequestMethod.GET) {
            return true;                                   // anyone may read
        }
        if (path.startsWith("/api/team/") || path.equals("/api/organization")) {
            return role.equals("ADMIN");                   // team and settings
        }
        return !role.equals("VIEWER");                     // records: ADMIN and ACCOUNTANT
    }

    private record Endpoint(RequestMethod method, String path) {
    }

    private List<Endpoint> endpoints() {
        List<Endpoint> endpoints = new ArrayList<>();
        handlerMapping.getHandlerMethods().forEach((info, handler) -> {
            for (String path : info.getPathPatternsCondition().getPatternValues()) {
                if (!path.startsWith("/api/") || PUBLIC.contains(path)) {
                    continue;
                }
                for (RequestMethod method : info.getMethodsCondition().getMethods()) {
                    endpoints.add(new Endpoint(method, path));
                }
            }
        });
        return endpoints;
    }

    private MvcTestResult call(TestAccounts.Account account, Endpoint endpoint) {
        String uri = endpoint.path().replaceAll("\\{[^}]+}", "999999999");
        return switch (endpoint.method()) {
            case GET -> accounts.get(account, uri);
            case POST -> accounts.send(account, mvc.post().uri(uri), "{}");
            case PUT -> accounts.send(account, mvc.put().uri(uri), "{}");
            case DELETE -> accounts.send(account, mvc.delete().uri(uri), null);
            default -> throw new IllegalStateException("No rule for " + endpoint);
        };
    }

    @Test
    void everyEndpointFollowsTheRoleRules() {
        accounts = new TestAccounts(mvc, jdbc);
        TestAccounts.Account admin = accounts.signup("Role Rules Traders");
        var byRole = new java.util.LinkedHashMap<String, TestAccounts.Account>();
        byRole.put("ADMIN", admin);
        byRole.put("ACCOUNTANT", accounts.join(admin, "ACCOUNTANT"));
        byRole.put("VIEWER", accounts.join(admin, "VIEWER"));

        List<Endpoint> endpoints = endpoints();
        assertThat(endpoints).as("endpoints found").hasSizeGreaterThan(40);

        List<String> wrong = new ArrayList<>();
        int refused = 0;
        for (Endpoint endpoint : endpoints) {
            for (var entry : byRole.entrySet()) {
                int status = call(entry.getValue(), endpoint).getResponse().getStatus();
                boolean expected = allowed(entry.getKey(), endpoint.method(), endpoint.path());
                boolean actual = status != 401 && status != 403;
                if (!actual) {
                    refused++;
                }
                if (expected != actual || status == 401) {
                    wrong.add("%s %s as %s: %d (expected %s)".formatted(endpoint.method(), endpoint.path(),
                            entry.getKey(), status, expected ? "allowed" : "403"));
                }
            }
        }
        assertThat(wrong).as("endpoints that break the role rules").isEmpty();
        assertThat(refused).as("some calls must have been refused").isGreaterThan(20);
    }
}
