package com.finbooks.ledger;

import java.time.LocalDate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.finbooks.ledger.LedgerModels.AccountLedgerResponse;
import com.finbooks.ledger.LedgerModels.AccountsResponse;
import com.finbooks.ledger.LedgerModels.TrialBalanceResponse;

/** Reading the ledger. All GET, so every member may call them; only the app itself writes entries. */
@RestController
@RequestMapping("/api")
public class LedgerController {

    private final LedgerReadService ledgerReadService;

    public LedgerController(LedgerReadService ledgerReadService) {
        this.ledgerReadService = ledgerReadService;
    }

    @GetMapping("/accounts")
    public AccountsResponse accounts(@RequestParam(required = false) LocalDate asOf) {
        return ledgerReadService.accounts(asOf);
    }

    @GetMapping("/accounts/{id}/ledger")
    public AccountLedgerResponse accountLedger(@PathVariable Long id, @RequestParam LocalDate from,
            @RequestParam LocalDate to) {
        return ledgerReadService.accountLedger(id, from, to);
    }

    @GetMapping("/reports/trial-balance")
    public TrialBalanceResponse trialBalance(@RequestParam(required = false) LocalDate asOf) {
        return ledgerReadService.trialBalance(asOf);
    }
}
