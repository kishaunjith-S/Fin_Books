package com.finbooks.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

import jakarta.servlet.http.Cookie;

/**
 * The whole app with its real security filter chain and database: what a browser would
 * experience. Each test signs up its own organizations (real commits) and deletes them after.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowTest {

    private static final String PASSWORD = "correct horse battery";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<Long> organizationIds = new ArrayList<>();
    private final List<String> emails = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (Long id : organizationIds) {
            jdbc.queryForObject("SELECT purge_organization_ledger(?)", Object.class, id);  // the ledger only goes this way
            jdbc.update("DELETE FROM expense_categories WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM organization_members WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM refresh_tokens WHERE organization_id = ?", id);
            jdbc.update("DELETE FROM organizations WHERE id = ?", id);
        }
        for (String email : emails) {
            jdbc.update("DELETE FROM users WHERE email = ?", email);
        }
    }

    /** What a sign-up or login gave back. */
    private record Login(String accessToken, String refreshToken, long organizationId, MvcTestResult result) {
    }

    private Login signup(String organizationName) {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        emails.add(email);
        MvcTestResult result = mvc.post().uri("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"organizationName": "%s", "stateCode": "29", "fullName": "Asha Rao",
                         "email": "%s", "password": "%s"}
                        """.formatted(organizationName, email.toUpperCase(), PASSWORD))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.CREATED);
        Login login = read(result);
        organizationIds.add(login.organizationId());
        return login;
    }

    private MvcTestResult login(String email, String password) {
        return mvc.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password))
                .exchange();
    }

    private MvcTestResult refresh(String refreshToken) {
        return mvc.post().uri("/api/auth/refresh").cookie(new Cookie(AuthController.REFRESH_COOKIE, refreshToken)).exchange();
    }

    private static Login read(MvcTestResult result) {
        String body = body(result);
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        String refreshToken = setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
        Number organizationId = JsonPath.read(body, "$.user.organizationId");
        return new Login(JsonPath.read(body, "$.accessToken"), refreshToken, organizationId.longValue(), result);
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private MvcTestResult get(String uri, String accessToken) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange();
    }

    @Test
    void signupCreatesTheOrganizationAndTheTokenOpensTheApi() {
        Login asha = signup("Rao Traders");

        String setCookie = asha.result().getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/auth");
        assertThat(asha.result().getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");

        MvcTestResult me = get("/api/auth/me", asha.accessToken());
        assertThat(me).hasStatus(HttpStatus.OK);
        assertThat(me).bodyJson().extractingPath("$.organizationName").isEqualTo("Rao Traders");
        assertThat(me).bodyJson().extractingPath("$.role").isEqualTo("ADMIN");
        assertThat(me).bodyJson().extractingPath("$.email").asString().isEqualTo(emails.getFirst()); // stored in lower case

        // The new organization got the default expense categories.
        assertThat(get("/api/expense-categories", asha.accessToken())).bodyJson()
                .extractingPath("$.length()").isEqualTo(9);
        // Only a hash of the refresh token is stored.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE token_hash = ?", Integer.class,
                AuthService.hash(asha.refreshToken()))).isEqualTo(1);
    }

    @Test
    void apiWithoutATokenIs401ButHealthIsPublic() {
        MvcTestResult result = mvc.get().uri("/api/customers").exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).hasHeader("WWW-Authenticate", "Bearer");
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Log in to continue.");
        assertThat(mvc.get().uri("/api/health").exchange()).hasStatus(HttpStatus.OK);
    }

    @Test
    void expiredTamperedAndForeignTokensAre401() {
        Login asha = signup("Rao Traders");

        String expired = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("fin-books").subject("1").claim("org", asha.organizationId())
                        .claim("role", "ADMIN").issuedAt(Instant.now().minusSeconds(7200))
                        .expiresAt(Instant.now().minusSeconds(3600)).build())).getTokenValue();

        // Same token, one claim changed: the signature no longer matches.
        String[] parts = asha.accessToken().split("\\.");
        String tampered = parts[0] + "." + parts[1].substring(0, parts[1].length() - 2) + "AA." + parts[2];

        // Well-formed, but signed with somebody else's key.
        JwtEncoder stranger = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(("x".repeat(48)).getBytes(), "HmacSHA256")));
        String foreign = stranger.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("fin-books").subject("1").claim("org", asha.organizationId())
                        .claim("role", "ADMIN").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600))
                        .build())).getTokenValue();

        for (String token : List.of(expired, tampered, foreign, "not-a-jwt")) {
            assertThat(get("/api/customers", token)).hasStatus(HttpStatus.UNAUTHORIZED);
        }
        assertThat(get("/api/customers", asha.accessToken())).hasStatus(HttpStatus.OK);
    }

    @Test
    void oneOrganizationCannotSeeOrChangeAnothersRecords() {
        Login asha = signup("Rao Traders");
        Login ben = signup("Ben Hardware");
        Number ashasCategoryId = JsonPath.read(body(get("/api/expense-categories", asha.accessToken())), "$[0].id");

        // Ben's list has only his own 9 categories, and Asha's category id is "not found" for him.
        MvcTestResult bensList = get("/api/expense-categories", ben.accessToken());
        assertThat(bensList).bodyJson().extractingPath("$.length()").isEqualTo(9);
        assertThat(body(bensList)).doesNotContain("\"id\":" + ashasCategoryId + ",");

        MvcTestResult rename = mvc.put().uri("/api/expense-categories/" + ashasCategoryId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ben.accessToken())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Hacked\"}").exchange();
        assertThat(rename).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswerAndFiveFailuresLockTheAccount() {
        signup("Rao Traders");
        String email = emails.getFirst();

        MvcTestResult unknown = login("nobody-" + UUID.randomUUID() + "@example.com", PASSWORD);
        MvcTestResult wrong = login(email, "wrong password!!");
        assertThat(unknown).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(body(unknown)).isEqualTo(body(wrong));

        for (int i = 0; i < 4; i++) {
            login(email, "wrong password!!");
        }
        // Five wrong in a row: now even the right password is refused for a while.
        assertThat(login(email, PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(jdbc.queryForObject("SELECT locked_until > now() FROM users WHERE email = ?", Boolean.class, email))
                .isTrue();
    }

    @Test
    void rightPasswordLogsInWithAnyCaseOfEmail() {
        signup("Rao Traders");

        MvcTestResult result = login("  " + emails.getFirst().toUpperCase() + " ", PASSWORD);

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(get("/api/auth/me", read(result).accessToken())).hasStatus(HttpStatus.OK);
    }

    @Test
    void refreshTokenWorksOnceAndAReusedOneEndsEverySession() {
        Login asha = signup("Rao Traders");

        MvcTestResult first = refresh(asha.refreshToken());
        assertThat(first).hasStatus(HttpStatus.OK);
        String newRefreshToken = read(first).refreshToken();
        assertThat(newRefreshToken).isNotEqualTo(asha.refreshToken());
        assertThat(get("/api/auth/me", read(first).accessToken())).hasStatus(HttpStatus.OK);

        // The old token again: someone kept a copy. Refused, and the new one is ended too.
        assertThat(refresh(asha.refreshToken())).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(refresh(newRefreshToken)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void expiredOrMissingRefreshTokenIs401() {
        Login asha = signup("Rao Traders");
        jdbc.update("UPDATE refresh_tokens SET created_at = now() - interval '20 days', expires_at = now() - interval '1 day'"
                + " WHERE token_hash = ?", AuthService.hash(asha.refreshToken()));

        assertThat(refresh(asha.refreshToken())).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.post().uri("/api/auth/refresh").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void logoutEndsTheSessionAndDeletesTheCookie() {
        Login asha = signup("Rao Traders");

        MvcTestResult logout = mvc.post().uri("/api/auth/logout")
                .cookie(new Cookie(AuthController.REFRESH_COOKIE, asha.refreshToken())).exchange();

        assertThat(logout).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(logout.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        assertThat(refresh(asha.refreshToken())).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void signupRules() {
        Login asha = signup("Rao Traders");

        MvcTestResult duplicate = mvc.post().uri("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"organizationName": "Copy", "stateCode": "29", "fullName": "A", "email": "%s", "password": "%s"}
                        """.formatted(emails.getFirst(), PASSWORD)).exchange();
        assertThat(duplicate).hasStatus(HttpStatus.CONFLICT);

        MvcTestResult weak = mvc.post().uri("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"organizationName": "X", "stateCode": "29", "gstin": "27ABCDE1234F1Z5",
                         "fullName": "A", "email": "not-an-email", "password": "short"}
                        """).exchange();
        assertThat(weak).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(weak).bodyJson().extractingPath("$.fieldErrors.password").isEqualTo("must be 12 to 64 characters");
        assertThat(weak).bodyJson().extractingPath("$.fieldErrors.email").isEqualTo("must be a well-formed email address");
        assertThat(weak).bodyJson().extractingPath("$.fieldErrors.gstin").asString().contains("state");
        assertThat(asha.accessToken()).isNotBlank();
    }
}
