package com.finbooks.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.finbooks.common.crypto.SecureTokens;
import com.finbooks.security.TestAccounts.Account;
import com.jayway.jsonpath.JsonPath;

/** Invitations, team changes and switching organizations, through the whole app. */
@SpringBootTest
@AutoConfigureMockMvc
class TeamFlowTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private TestAccounts accounts;
    private Account admin;

    @BeforeEach
    void setUp() {
        accounts = new TestAccounts(mvc, jdbc);
        admin = accounts.signup("Team Traders");
    }

    @AfterEach
    void cleanUp() {
        accounts.cleanUp();
    }

    private Long memberId(Account account) {
        return jdbc.queryForObject("SELECT id FROM organization_members WHERE user_id = ? AND organization_id = ?",
                Long.class, account.userId(), account.organizationId());
    }

    @Test
    void anInvitedPersonSetsTheirOwnPasswordAndJoinsWithTheInvitedRole() {
        String email = accounts.newEmail();
        String token = accounts.invite(admin, email.toUpperCase(), "ACCOUNTANT");
        // Only the hash is stored.
        assertThat(jdbc.queryForObject("SELECT token_hash FROM organization_invitations WHERE email = ?",
                String.class, email)).isEqualTo(SecureTokens.hash(token));

        MvcTestResult details = mvc.get().uri("/api/auth/invitations/" + token).exchange();
        assertThat(details).hasStatus(HttpStatus.OK);
        assertThat(details).bodyJson().extractingPath("$.organizationName").isEqualTo("Team Traders");
        assertThat(details).bodyJson().extractingPath("$.accountExists").isEqualTo(false);

        assertThat(accounts.accept(token, "Ravi", "short")).hasStatus(HttpStatus.BAD_REQUEST);
        MvcTestResult joined = accounts.accept(token, "Ravi Kumar", TestAccounts.PASSWORD);
        assertThat(joined).hasStatus(HttpStatus.OK);
        Account ravi = TestAccounts.read(joined);
        assertThat(ravi.organizationId()).isEqualTo(admin.organizationId());
        assertThat(joined).bodyJson().extractingPath("$.user.role").isEqualTo("ACCOUNTANT");

        // Used once; and the team list shows both people, open invitations none.
        assertThat(mvc.get().uri("/api/auth/invitations/" + token).exchange()).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(accounts.accept(token, "Copy", TestAccounts.PASSWORD)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(accounts.get(ravi, "/api/team/members")).bodyJson().extractingPath("$.length()").isEqualTo(2);
        assertThat(accounts.get(admin, "/api/team/invitations")).bodyJson().extractingPath("$.length()").isEqualTo(0);
    }

    @Test
    void someoneWithAnAccountJoinsWithTheirExistingPasswordAndCanSwitchBetweenOrganizations() {
        Account other = accounts.signup("Other Traders");
        String token = accounts.invite(admin, other.email(), "VIEWER");

        assertThat(mvc.get().uri("/api/auth/invitations/" + token).exchange()).bodyJson()
                .extractingPath("$.accountExists").isEqualTo(true);
        assertThat(accounts.accept(token, null, "not the password!")).hasStatus(HttpStatus.UNAUTHORIZED);
        MvcTestResult joined = accounts.accept(token, null, TestAccounts.PASSWORD);
        assertThat(joined).hasStatus(HttpStatus.OK);
        Account inTeamTraders = TestAccounts.read(joined);
        assertThat(inTeamTraders.organizationId()).isEqualTo(admin.organizationId());

        assertThat(accounts.get(inTeamTraders, "/api/auth/organizations")).bodyJson()
                .extractingPath("$.length()").isEqualTo(2);

        MvcTestResult switched = accounts.send(inTeamTraders, mvc.post().uri("/api/auth/switch-organization"),
                "{\"organizationId\": %d}".formatted(other.organizationId()));
        assertThat(switched).hasStatus(HttpStatus.OK);
        assertThat(switched).bodyJson().extractingPath("$.user.organizationName").isEqualTo("Other Traders");
        assertThat(switched).bodyJson().extractingPath("$.user.role").isEqualTo("ADMIN");

        // Not a member of a stranger's organization: 404, no tokens.
        Account stranger = accounts.signup("Stranger Traders");
        assertThat(accounts.send(inTeamTraders, mvc.post().uri("/api/auth/switch-organization"),
                "{\"organizationId\": %d}".formatted(stranger.organizationId()))).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void cancelledExpiredAndReplacedLinksStopWorking() {
        String email = accounts.newEmail();
        String first = accounts.invite(admin, email, "VIEWER");
        Number id = JsonPath.read(TestAccounts.body(accounts.get(admin, "/api/team/invitations")), "$[0].id");

        // Same email again while open: 409. A new link replaces the old one.
        assertThat(accounts.send(admin, mvc.post().uri("/api/team/invitations"),
                "{\"email\": \"%s\", \"role\": \"VIEWER\"}".formatted(email))).hasStatus(HttpStatus.CONFLICT);
        String second = JsonPath.read(TestAccounts.body(
                accounts.send(admin, mvc.post().uri("/api/team/invitations/" + id + "/link"), null)), "$.token");
        assertThat(mvc.get().uri("/api/auth/invitations/" + first).exchange()).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/auth/invitations/" + second).exchange()).hasStatus(HttpStatus.OK);

        jdbc.update("UPDATE organization_invitations SET created_at = now() - interval '9 days',"
                + " expires_at = now() - interval '2 days' WHERE id = ?", id.longValue());
        assertThat(accounts.accept(second, "Late", TestAccounts.PASSWORD)).hasStatus(HttpStatus.NOT_FOUND);

        assertThat(accounts.send(admin, mvc.delete().uri("/api/team/invitations/" + id), null))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(accounts.get(admin, "/api/team/invitations")).bodyJson().extractingPath("$.length()").isEqualTo(0);
        // Cancelled, so the same person can be invited again.
        accounts.invite(admin, email, "VIEWER");
    }

    @Test
    void aRemovedMemberIsRefusedOnTheirVeryNextRequest() {
        Account ravi = accounts.join(admin, "ACCOUNTANT");
        assertThat(accounts.get(ravi, "/api/customers")).hasStatus(HttpStatus.OK);

        assertThat(accounts.send(admin, mvc.delete().uri("/api/team/members/" + memberId(ravi)), null))
                .hasStatus(HttpStatus.NO_CONTENT);

        // Same, still unexpired access token: refused at once, and it cannot be renewed.
        assertThat(accounts.get(ravi, "/api/customers")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(accounts.refresh(ravi.refreshToken())).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aRoleChangeAppliesAtOnce() {
        Account ravi = accounts.join(admin, "VIEWER");
        String newCategory = "{\"name\": \"Fuel\"}";
        assertThat(accounts.send(ravi, mvc.post().uri("/api/expense-categories"), newCategory))
                .hasStatus(HttpStatus.FORBIDDEN);

        assertThat(accounts.send(admin, mvc.put().uri("/api/team/members/" + memberId(ravi) + "/role"),
                "{\"role\": \"ACCOUNTANT\"}")).hasStatus(HttpStatus.OK);

        // The token still says VIEWER; the database says ACCOUNTANT, and that is what counts.
        assertThat(accounts.send(ravi, mvc.post().uri("/api/expense-categories"), newCategory))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void theOrganizationAlwaysKeepsAnAdminAndNobodyChangesTheirOwnRole() {
        Long adminMemberId = memberId(admin);
        assertThat(accounts.send(admin, mvc.put().uri("/api/team/members/" + adminMemberId + "/role"),
                "{\"role\": \"VIEWER\"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(accounts.send(admin, mvc.delete().uri("/api/team/members/" + adminMemberId), null))
                .hasStatus(HttpStatus.CONFLICT);

        // With a second admin, the first may leave; then the second is the last and cannot.
        Account second = accounts.join(admin, "ADMIN");
        assertThat(accounts.send(second, mvc.delete().uri("/api/team/members/" + adminMemberId), null))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(accounts.send(second, mvc.delete().uri("/api/team/members/" + memberId(second)), null))
                .hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void anAdminCannotTouchAnotherOrganizationsMembers() {
        Account stranger = accounts.signup("Stranger Traders");
        assertThat(accounts.send(admin, mvc.delete().uri("/api/team/members/" + memberId(stranger)), null))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(accounts.get(stranger, "/api/team/members")).bodyJson().extractingPath("$.length()").isEqualTo(1);
    }
}
