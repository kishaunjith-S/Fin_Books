package com.finbooks.ledger;

import java.net.URI;
import java.time.LocalDate;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.finbooks.common.response.PageResponse;
import com.finbooks.ledger.AccountRequests.CreateAccountRequest;
import com.finbooks.ledger.AccountRequests.UpdateAccountRequest;
import com.finbooks.ledger.JournalModels.CreateJournalRequest;
import com.finbooks.ledger.JournalModels.JournalResponse;
import com.finbooks.ledger.JournalModels.JournalSummary;
import com.finbooks.ledger.LedgerModels.AccountBalance;
import com.finbooks.ledger.LedgerModels.AccountLedgerResponse;
import com.finbooks.ledger.LedgerModels.AccountsResponse;
import com.finbooks.ledger.LedgerModels.BalanceSheetResponse;
import com.finbooks.ledger.LedgerModels.ProfitAndLossResponse;
import com.finbooks.ledger.LedgerModels.TrialBalanceResponse;

import jakarta.validation.Valid;

/**
 * The chart of accounts, manual journals and the reports read from the ledger. GETs are open
 * to every member; changes need ADMIN or ACCOUNTANT (SecurityConfig).
 */
@RestController
@RequestMapping("/api")
public class LedgerController {

    private final LedgerReadService ledgerReadService;
    private final AccountService accountService;
    private final JournalService journalService;

    public LedgerController(LedgerReadService ledgerReadService, AccountService accountService,
            JournalService journalService) {
        this.ledgerReadService = ledgerReadService;
        this.accountService = accountService;
        this.journalService = journalService;
    }

    // --- accounts ---

    @GetMapping("/accounts")
    public AccountsResponse accounts(@RequestParam(required = false) LocalDate asOf) {
        return ledgerReadService.accounts(asOf);
    }

    @PostMapping("/accounts")
    public ResponseEntity<AccountBalance> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        AccountBalance created = accountService.createAccount(request);
        return ResponseEntity.created(URI.create("/api/accounts/" + created.id())).body(created);
    }

    @PutMapping("/accounts/{id}")
    public AccountBalance updateAccount(@PathVariable Long id, @Valid @RequestBody UpdateAccountRequest request) {
        return accountService.updateAccount(id, request);
    }

    @PostMapping("/accounts/{id}/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivateAccount(@PathVariable Long id) {
        accountService.setActive(id, false);
    }

    @PostMapping("/accounts/{id}/activate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void activateAccount(@PathVariable Long id) {
        accountService.setActive(id, true);
    }

    @GetMapping("/accounts/{id}/ledger")
    public AccountLedgerResponse accountLedger(@PathVariable Long id, @RequestParam LocalDate from,
            @RequestParam LocalDate to, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return ledgerReadService.accountLedger(id, from, to, page, size);
    }

    // --- journals ---

    /** GET /api/journals?page=0&size=20: manual journals and their reversals, newest first. */
    @GetMapping("/journals")
    public PageResponse<JournalSummary> listJournals(Pageable pageable) {
        return journalService.listJournals(pageable);
    }

    /** Any journal entry, including those of invoices, payments and expenses. */
    @GetMapping("/journals/{id}")
    public JournalResponse getJournal(@PathVariable Long id) {
        return journalService.getJournal(id);
    }

    @PostMapping("/journals")
    public ResponseEntity<JournalResponse> createJournal(@Valid @RequestBody CreateJournalRequest request) {
        JournalResponse created = journalService.createJournal(request);
        return ResponseEntity.created(URI.create("/api/journals/" + created.id())).body(created);
    }

    @PostMapping("/journals/{id}/reverse")
    public ResponseEntity<JournalResponse> reverseJournal(@PathVariable Long id) {
        JournalResponse reversal = journalService.reverseJournal(id);
        return ResponseEntity.created(URI.create("/api/journals/" + reversal.id())).body(reversal);
    }

    // --- reports ---

    @GetMapping("/reports/trial-balance")
    public TrialBalanceResponse trialBalance(@RequestParam(required = false) LocalDate asOf) {
        return ledgerReadService.trialBalance(asOf);
    }

    @GetMapping("/reports/profit-and-loss")
    public ProfitAndLossResponse profitAndLoss(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return ledgerReadService.profitAndLoss(from, to);
    }

    @GetMapping("/reports/balance-sheet")
    public BalanceSheetResponse balanceSheet(@RequestParam(required = false) LocalDate asOf) {
        return ledgerReadService.balanceSheet(asOf);
    }
}
