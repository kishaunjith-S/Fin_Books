package com.finbooks.ledger;

import com.finbooks.common.payment.PaymentMode;

/** The accounts every organization has, which the app posts to by itself (V14 creates them too). */
public enum SystemAccount implements AccountRef {
    CASH("1000", "Cash", AccountType.ASSET),
    BANK("1010", "Bank", AccountType.ASSET),
    RECEIVABLE("1100", "Accounts receivable", AccountType.ASSET),
    INPUT_CGST("1200", "Input CGST", AccountType.ASSET),
    INPUT_SGST("1210", "Input SGST", AccountType.ASSET),
    INPUT_IGST("1220", "Input IGST", AccountType.ASSET),
    OUTPUT_CGST("2100", "Output CGST", AccountType.LIABILITY),
    OUTPUT_SGST("2110", "Output SGST", AccountType.LIABILITY),
    OUTPUT_IGST("2120", "Output IGST", AccountType.LIABILITY),
    OWNER_CAPITAL("3000", "Owner's capital", AccountType.EQUITY),
    SALES("4000", "Sales", AccountType.INCOME);

    private final String code;
    private final String accountName;
    private final AccountType type;

    SystemAccount(String code, String accountName, AccountType type) {
        this.code = code;
        this.accountName = accountName;
        this.type = type;
    }

    /** Cash payments go to Cash; bank transfers, UPI, cheques and cards to Bank. */
    public static SystemAccount forPaymentMode(PaymentMode mode) {
        return mode == PaymentMode.CASH ? CASH : BANK;
    }

    public String getCode() {
        return code;
    }

    public String getAccountName() {
        return accountName;
    }

    public AccountType getType() {
        return type;
    }
}
