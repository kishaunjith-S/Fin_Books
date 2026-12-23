package com.finbooks.ledger;

import java.math.BigDecimal;

/** One line to post: an amount debited or credited to an account. */
public record Posting(AccountRef account, BigDecimal debit, BigDecimal credit) {

    public static Posting debit(AccountRef account, BigDecimal amount) {
        return new Posting(account, amount, BigDecimal.ZERO);
    }

    public static Posting credit(AccountRef account, BigDecimal amount) {
        return new Posting(account, BigDecimal.ZERO, amount);
    }

    /** Zero lines (no IGST on a same-state invoice, say) are left out of the entry. */
    boolean isZero() {
        return debit.signum() == 0 && credit.signum() == 0;
    }
}
