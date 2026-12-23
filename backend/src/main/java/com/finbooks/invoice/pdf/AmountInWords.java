package com.finbooks.invoice.pdf;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/**
 * 295295.00 -> "Rupees Two Lakh Ninety-Five Thousand Two Hundred Ninety-Five Only".
 *
 * Indian numbering groups digits as 2,95,295 (thousand, lakh = 1,00,000, crore = 1,00,00,000),
 * not 295,295 (thousand, million). Above 99 crore there is no common bigger word, so the
 * number of crores is itself written in lakhs and thousands ("Five Lakh Crore").
 */
public final class AmountInWords {

    private static final String[] ONES = {
        "Zero", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
        "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"
    };
    private static final String[] TENS = {
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    };

    private static final BigInteger CRORE = BigInteger.valueOf(10_000_000);

    private AmountInWords() {
    }

    public static String of(BigDecimal amount) {
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("Amount must not be negative: " + amount);
        }
        // Whole paise only. stripTrailingZeros: 1475.00 has scale 2, 1475 has scale 0; both fine.
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Amount has fractions of a paisa: " + amount);
        }

        BigInteger rupees = amount.toBigInteger();
        int paise = amount.subtract(new BigDecimal(rupees)).movePointRight(2).intValueExact();

        StringBuilder words = new StringBuilder("Rupees ").append(rupees.signum() == 0 ? "Zero" : words(rupees));
        if (paise > 0) {
            words.append(" and ").append(belowHundred(paise)).append(" Paise");
        }
        return words.append(" Only").toString();
    }

    /** A whole number above zero, in Indian groups. */
    private static String words(BigInteger number) {
        List<String> parts = new ArrayList<>();

        BigInteger[] croresAndRest = number.divideAndRemainder(CRORE);
        if (croresAndRest[0].signum() > 0) {
            parts.add(words(croresAndRest[0]) + " Crore");
        }
        int rest = croresAndRest[1].intValueExact(); // below one crore: fits an int

        int lakhs = rest / 100_000;
        int thousands = rest / 1_000 % 100;
        int hundreds = rest / 100 % 10;
        int lastTwo = rest % 100;
        if (lakhs > 0) parts.add(belowHundred(lakhs) + " Lakh");
        if (thousands > 0) parts.add(belowHundred(thousands) + " Thousand");
        if (hundreds > 0) parts.add(ONES[hundreds] + " Hundred");
        if (lastTwo > 0) parts.add(belowHundred(lastTwo));

        return String.join(" ", parts);
    }

    /** 1..99 -> "One" .. "Ninety-Nine". */
    private static String belowHundred(int number) {
        if (number < 20) {
            return ONES[number];
        }
        int ones = number % 10;
        return TENS[number / 10] + (ones == 0 ? "" : "-" + ONES[ones]);
    }
}
