package com.finbooks.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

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

import com.finbooks.common.maintenance.NightlyCleanup;
import com.finbooks.security.TestAccounts.Account;

/**
 * Real rows made through the API, then aged with SQL: what is past the 30 days goes, what is
 * newer stays, whatever its state.
 */
@SpringBootTest
@AutoConfigureMockMvc
class NightlyCleanupTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private NightlyCleanup cleanup;

    private TestAccounts accounts;

    @BeforeEach
    void setUp() {
        accounts = new TestAccounts(mvc, jdbc);
    }

    @AfterEach
    void cleanUp() {
        accounts.cleanUp();
    }

    /** Moves a row back in time; created_at moves too, as its CHECK wants it before expires_at. */
    private void expire(String table, long id, int daysAgo) {
        jdbc.update("UPDATE " + table + " SET created_at = now() - make_interval(days => ? + 20), "
                + "expires_at = now() - make_interval(days => ?) WHERE id = ?", daysAgo, daysAgo, id);
    }

    private List<Long> ids(String table, long organizationId) {
        return jdbc.queryForList("SELECT id FROM " + table + " WHERE organization_id = ? ORDER BY id", Long.class,
                organizationId);
    }

    @Test
    void deletesLoginRowsMoreThan30DaysPastExpiry_andKeepsTheRest() {
        Account admin = accounts.signup("Tidy Traders");
        // Three more sessions: four refresh tokens in all, the sign-up's first.
        Account latest = admin;
        for (int i = 0; i < 3; i++) {
            MvcTestResult login = mvc.post().uri("/api/auth/login").contentType("application/json").content("""
                    {"email": "%s", "password": "%s"}""".formatted(admin.email(), TestAccounts.PASSWORD)).exchange();
            assertThat(login).hasStatus(HttpStatus.OK);
            latest = TestAccounts.read(login);
        }
        accounts.invite(admin, accounts.newEmail(), "VIEWER");
        accounts.invite(admin, accounts.newEmail(), "VIEWER");
        accounts.join(admin, "ACCOUNTANT");   // an accepted invitation
        List<Long> tokens = ids("refresh_tokens", admin.organizationId());
        List<Long> invitations = ids("organization_invitations", admin.organizationId());
        assertThat(tokens).hasSizeGreaterThanOrEqualTo(4);
        assertThat(invitations).hasSize(3);

        expire("refresh_tokens", tokens.get(0), 31);          // gone
        expire("refresh_tokens", tokens.get(1), 29);          // expired, but kept for reuse detection
        jdbc.update("UPDATE refresh_tokens SET revoked_at = now() WHERE id = ?", tokens.get(2));  // revoked: kept
        expire("organization_invitations", invitations.get(0), 40);   // open, long expired: gone
        expire("organization_invitations", invitations.get(2), 31);   // accepted, long expired: gone
        jdbc.update("UPDATE organization_invitations SET cancelled_at = now() WHERE id = ?", invitations.get(1));

        cleanup.run();

        assertThat(ids("refresh_tokens", admin.organizationId())).doesNotContain(tokens.get(0))
                .contains(tokens.get(1), tokens.get(2), tokens.get(3));
        assertThat(ids("organization_invitations", admin.organizationId())).containsExactly(invitations.get(1));
        // The member who joined through the deleted invitation is still a member.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM organization_members WHERE organization_id = ?",
                Integer.class, admin.organizationId())).isEqualTo(2);
        // The newest session still works; the deleted one is simply unknown now.
        assertThat(accounts.refresh(latest.refreshToken())).hasStatus(HttpStatus.OK);
        assertThat(accounts.refresh(admin.refreshToken())).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
