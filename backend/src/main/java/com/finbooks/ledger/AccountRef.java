package com.finbooks.ledger;

/**
 * Which account a posting goes to, named the way the posting code knows it: a system
 * account (SystemAccount.SALES) or the account of an expense category. LedgerService
 * turns it into the organization's actual account.
 */
public sealed interface AccountRef permits SystemAccount, AccountRef.ExpenseCategoryAccount {

    /** The expense account of expense category categoryId. */
    static AccountRef expenseCategory(Long categoryId) {
        return new ExpenseCategoryAccount(categoryId);
    }

    record ExpenseCategoryAccount(Long categoryId) implements AccountRef {
    }
}
