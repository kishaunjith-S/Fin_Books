package com.finbooks.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.finbooks.ledger.LedgerModels.AccountBalance;

/** Web-layer tests for accounts and journals: request validation before any service runs. */
@WebMvcTest(LedgerController.class)
@AutoConfigureMockMvc(addFilters = false)
class LedgerControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean private LedgerReadService ledgerReadService;
    @MockitoBean private AccountService accountService;
    @MockitoBean private JournalService journalService;

    private MvcTestResult post(String uri, String json) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    @Test
    void aNewAccountIs201WithItsLocation() {
        BigDecimal zero = new BigDecimal("0.00");
        when(accountService.createAccount(any())).thenReturn(new AccountBalance(7L, "2500", "Bank loan",
                AccountType.LIABILITY, null, null, true, zero, zero, zero));

        MvcTestResult result = post("/api/accounts", """
                {"code": "2500", "name": "Bank loan", "type": "LIABILITY"}""");

        assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/accounts/7");
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo("LIABILITY");
    }

    @Test
    void badAccountBodiesAre400() {
        assertThat(post("/api/accounts", """
                {"code": "25a", "name": "Loan", "type": "LIABILITY"}""")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/api/accounts", """
                {"code": "2500", "name": " ", "type": "LIABILITY"}""")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/api/accounts", """
                {"code": "2500", "name": "Loan", "type": "SAVINGS"}""")).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(accountService);
    }

    @Test
    void badJournalBodiesAre400() {
        // One line only, a negative amount, three decimals, no description.
        assertThat(post("/api/journals", """
                {"date": "2026-12-01", "description": "x", "lines": [{"accountId": 1, "debit": 10}]}"""))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/api/journals", """
                {"date": "2026-12-01", "description": "x",
                 "lines": [{"accountId": 1, "debit": -10}, {"accountId": 2, "credit": -10}]}"""))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/api/journals", """
                {"date": "2026-12-01", "description": "x",
                 "lines": [{"accountId": 1, "debit": 1.005}, {"accountId": 2, "credit": 1.005}]}"""))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/api/journals", """
                {"date": "2026-12-01", "lines": [{"accountId": 1, "debit": 1}, {"accountId": 2, "credit": 1}]}"""))
                .hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(journalService);
    }
}
