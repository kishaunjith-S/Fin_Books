package com.finbooks.ledger;

/**
 * The five kinds of account. Assets and expenses grow with debits; liabilities, equity
 * and income grow with credits (their "normal side").
 */
public enum AccountType {
    ASSET(true),
    LIABILITY(false),
    EQUITY(false),
    INCOME(false),
    EXPENSE(true);

    private final boolean debitNormal;

    AccountType(boolean debitNormal) {
        this.debitNormal = debitNormal;
    }

    public boolean isDebitNormal() {
        return debitNormal;
    }
}
