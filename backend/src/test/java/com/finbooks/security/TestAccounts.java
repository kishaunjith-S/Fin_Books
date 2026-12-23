package com.finbooks.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * Real accounts made through the API, for whole-app tests: sign-up, invitations, requests with
 * a token. Remembers what it made so cleanUp() can delete it (these tests commit for real).
 */
final class TestAccounts {

    static final String PASSWORD = "correct horse battery";

    /** One logged-in session. */
    record Account(String email, String accessToken, String refreshToken, long organizationId, long userId) {
    }

    private final MockMvcTester mvc;
    private final JdbcTemplate jdbc;
    private final List<Long> organizationIds = new ArrayList<>();
    private final List<String> emails = new ArrayList<>();

    TestAccounts(MockMvcTester mvc, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.jdbc = jdbc;
    }

    String newEmail() {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        emails.add(email);
        return email;
    }

    Account signup(String organizationName) {
        MvcTestResult result = mvc.post().uri("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"organizationName": "%s", "stateCode": "29", "fullName": "Asha Rao",
                         "email": "%s", "password": "%s"}
                        """.formatted(organizationName, newEmail(), PASSWORD))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.CREATED);
        Account account = read(result);
        organizationIds.add(account.organizationId());
        return account;
    }

    /** Invites a new email; returns the link's token. */
    String invite(Account admin, String email, String role) {
        MvcTestResult result = send(admin, mvc.post().uri("/api/team/invitations"),
                "{\"email\": \"%s\", \"role\": \"%s\"}".formatted(email, role));
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(body(result), "$.token");
    }

    MvcTestResult accept(String token, String fullName, String password) {
        String fullNameJson = fullName == null ? "null" : "\"" + fullName + "\"";
        return mvc.post().uri("/api/auth/invitations/" + token + "/accept").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\": %s, \"password\": \"%s\"}".formatted(fullNameJson, password))
                .exchange();
    }

    /** A brand-new person invited into admin's organization with this role, logged in. */
    Account join(Account admin, String role) {
        String token = invite(admin, newEmail(), role);
        MvcTestResult result = accept(token, "Ravi " + role, PASSWORD);
        assertThat(result).hasStatus(HttpStatus.OK);
        return read(result);
    }

    MvcTestResult get(Account account, String uri) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + account.accessToken()).exchange();
    }

    MvcTestResult send(Account account, MockMvcTester.MockMvcRequestBuilder request, String json) {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + account.accessToken());
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return request.exchange();
    }

    MvcTestResult refresh(String refreshToken) {
        return mvc.post().uri("/api/auth/refresh").cookie(new Cookie(AuthController.REFRESH_COOKIE, refreshToken))
                .exchange();
    }

    static Account read(MvcTestResult result) {
        String body = body(result);
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        String refreshToken = setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
        Number organizationId = JsonPath.read(body, "$.user.organizationId");
        Number userId = JsonPath.read(body, "$.user.userId");
        return new Account(JsonPath.read(body, "$.user.email"), JsonPath.read(body, "$.accessToken"), refreshToken,
                organizationId.longValue(), userId.longValue());
    }

    static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    void cleanUp() {
        for (Long id : organizationIds) {
            jdbc.queryForObject("SELECT purge_organization_ledger(?)", Object.class, id);  // the ledger only goes this way
            jdbc.update("DELETE FROM expense_categories WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM organization_members WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM organizations WHERE id = ?", id);  // invitations and refresh tokens cascade
        }
        for (String email : emails) {
            jdbc.update("DELETE FROM users WHERE email = ?", email);
        }
    }
}
