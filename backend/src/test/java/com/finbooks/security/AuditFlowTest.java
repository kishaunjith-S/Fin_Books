package com.finbooks.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.IllegalTransactionStateException;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.security.TestAccounts.Account;
import com.jayway.jsonpath.JsonPath;

/**
 * The audit log through the whole app: real requests, real commits, then the activity list
 * read back as the admin would see it.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuditFlowTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuditLog auditLog;

    private TestAccounts accounts;

    @BeforeEach
    void setUp() {
        accounts = new TestAccounts(mvc, jdbc);
    }

    @AfterEach
    void cleanUp() {
        accounts.cleanUp();
    }

    /** The activity list, newest first: "ACTION | summary" per row. */
    private List<String> activity(Account account) {
        MvcTestResult result = accounts.get(account, "/api/audit-events?size=100");
        assertThat(result).hasStatus(HttpStatus.OK);
        List<Map<String, Object>> rows = JsonPath.read(TestAccounts.body(result), "$.content");
        return rows.stream().map(row -> row.get("action") + " | " + row.get("summary")).toList();
    }

    private long accountId(Account admin, String code) {
        List<Number> ids = JsonPath.read(TestAccounts.body(accounts.get(admin, "/api/accounts")),
                "$.accounts[?(@.code == '" + code + "')].id");
        return ids.getFirst().longValue();
    }

    @Test
    void changesAreLoggedWithWhoAndWhat_newestFirst() {
        Account admin = accounts.signup("Audit Traders");
        Account accountant = accounts.join(admin, "ACCOUNTANT");

        assertThat(accounts.send(admin, mvc.post().uri("/api/accounts"),
                "{\"code\": \"2500\", \"name\": \"Bank loan\", \"type\": \"LIABILITY\"}")).hasStatus(HttpStatus.CREATED);
        long loan = accountId(admin, "2500");
        long bank = accountId(admin, "1010");
        MvcTestResult journal = accounts.send(accountant, mvc.post().uri("/api/journals"), """
                {"date": "2026-12-01", "description": "Loan from SBI", "lines": [
                  {"accountId": %d, "debit": 250000}, {"accountId": %d, "credit": 250000}]}""".formatted(bank, loan));
        assertThat(journal).hasStatus(HttpStatus.CREATED);
        Number journalId = JsonPath.read(TestAccounts.body(journal), "$.id");
        assertThat(accounts.send(admin, mvc.post().uri("/api/journals/" + journalId + "/reverse"), null))
                .hasStatus(HttpStatus.CREATED);
        assertThat(accounts.send(admin, mvc.put().uri("/api/organization"),
                "{\"name\": \"Audit Traders Pvt Ltd\", \"stateCode\": \"29\"}")).hasStatus(HttpStatus.OK);

        List<String> rows = activity(admin);
        assertThat(rows).containsExactly(
                "ORGANIZATION_UPDATED | Changed the organization from Audit Traders (no GSTIN, state 29) "
                        + "to Audit Traders Pvt Ltd (no GSTIN, state 29)",
                "JOURNAL_REVERSED | Reversed manual journal \"Loan from SBI\" dated 2026-12-01",
                "JOURNAL_POSTED | Posted manual journal \"Loan from SBI\" dated 2026-12-01 for ₹2,50,000.00",
                "ACCOUNT_ADDED | Added account 2500 Bank loan (LIABILITY)",
                "MEMBER_JOINED | Ravi ACCOUNTANT (" + accountant.email() + ") joined as Accountant",
                "MEMBER_INVITED | Invited " + accountant.email() + " as Accountant",
                "ORGANIZATION_CREATED | Asha Rao (" + admin.email() + ") created Audit Traders");

        // Who: the journal was posted by the accountant, everything else by the admin.
        String body = TestAccounts.body(accounts.get(admin, "/api/audit-events?size=100"));
        assertThat(JsonPath.<List<String>>read(body, "$.content[?(@.action == 'JOURNAL_POSTED')].userName"))
                .containsExactly("Ravi ACCOUNTANT");
        assertThat(JsonPath.<List<String>>read(body, "$.content[?(@.action == 'JOURNAL_REVERSED')].userName"))
                .containsExactly("Asha Rao");
        assertThat(JsonPath.<List<Object>>read(body, "$.content[?(@.action == 'JOURNAL_POSTED')].entityType"))
                .containsExactly("JOURNAL");
        assertThat(JsonPath.<List<Number>>read(body, "$.content[?(@.action == 'JOURNAL_POSTED')].entityId"))
                .extracting(Number::longValue).containsExactly(journalId.longValue());
    }

    @Test
    void aRefusedChangeLeavesNoAuditRow() {
        Account admin = accounts.signup("Refused Traders");
        long cash = accountId(admin, "1000");
        long bank = accountId(admin, "1010");
        int before = activity(admin).size();

        // Unbalanced: refused before anything is saved.
        assertThat(accounts.send(admin, mvc.post().uri("/api/journals"), """
                {"date": "2026-12-01", "description": "Wrong", "lines": [
                  {"accountId": %d, "debit": 100}, {"accountId": %d, "credit": 90}]}""".formatted(cash, bank)))
                .hasStatus(HttpStatus.BAD_REQUEST);
        // Saving nothing new: no row either.
        assertThat(accounts.send(admin, mvc.put().uri("/api/organization"),
                "{\"name\": \"Refused Traders\", \"stateCode\": \"29\"}")).hasStatus(HttpStatus.OK);
        // The last admin cannot be demoted.
        Number memberId = JsonPath.read(TestAccounts.body(accounts.get(admin, "/api/team/members")), "$[0].id");
        assertThat(accounts.send(admin, mvc.put().uri("/api/team/members/" + memberId + "/role"),
                "{\"role\": \"VIEWER\"}")).hasStatus(HttpStatus.BAD_REQUEST);

        assertThat(activity(admin)).hasSize(before);
    }

    @Test
    void onlyAdminsReadIt_andOnlyTheirOwnOrganization() {
        Account admin = accounts.signup("Private Traders");
        Account accountant = accounts.join(admin, "ACCOUNTANT");
        Account viewer = accounts.join(admin, "VIEWER");
        Account other = accounts.signup("Other Traders");

        assertThat(accounts.get(accountant, "/api/audit-events")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(accounts.get(viewer, "/api/audit-events")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(activity(other)).containsExactly(
                "ORGANIZATION_CREATED | Asha Rao (" + other.email() + ") created Other Traders");
        assertThat(activity(admin)).hasSize(5);   // created, 2 invited, 2 joined
    }

    @Test
    void rowsCannotBeChanged_andRecordingNeedsTheCallersTransaction() {
        Account admin = accounts.signup("Locked Traders");

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE audit_events SET summary = 'nothing happened' WHERE organization_id = ?", admin.organizationId()))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("audit_events rows cannot be changed");

        // Outside a transaction there is no change for the row to belong to.
        assertThatThrownBy(() -> auditLog.recordFor(admin.organizationId(), admin.userId(),
                AuditAction.ORGANIZATION_UPDATED, AuditEntity.ORGANIZATION, admin.organizationId(), "orphan"))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(activity(admin)).hasSize(1);
    }
}
