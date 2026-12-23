package com.finbooks.invoice.pdf;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 295295 -> "₹2,95,295.00". Java's DecimalFormat cannot do this: it repeats one group size
 * (295,295), while Indian grouping puts the last three digits together, then pairs (2,95,295).
 */
final class IndianRupees {

    private IndianRupees() {
    }

    static String format(BigDecimal amount) {
        String plain = amount.setScale(2, RoundingMode.UNNECESSARY).abs().toPlainString();
        String whole = plain.substring(0, plain.length() - 3);
        String paise = plain.substring(plain.length() - 3); // ".00"

        StringBuilder grouped = new StringBuilder();
        int length = whole.length();
        for (int i = 0; i < length; i++) {
            int digitsLeft = length - i;
            // A comma before the last three digits, and before every pair to their left.
            if (i > 0 && (digitsLeft == 3 || (digitsLeft > 3 && (digitsLeft - 3) % 2 == 0))) {
                grouped.append(',');
            }
            grouped.append(whole.charAt(i));
        }
        return (amount.signum() < 0 ? "-₹" : "₹") + grouped + paise;
    }
}
