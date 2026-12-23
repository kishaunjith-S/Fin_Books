package com.finbooks.tax;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * GST for one invoice line or expense. Pure maths: no Spring, no database, so it is easy to test.
 *
 * Same state as the organization (intra-state supply): the rate is split in two halves,
 * CGST for the central government and SGST for the state. Different state (inter-state):
 * the whole rate is IGST. Every amount is rounded HALF_UP to the paisa, line by line.
 */
public final class GstCalculator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWO = new BigDecimal("2");
    private static final int PAISE = 2;

    /** The result for one line; all four values have exactly two decimals. */
    public record LineTax(BigDecimal amount, BigDecimal cgst, BigDecimal sgst, BigDecimal igst) {

        public BigDecimal totalTax() {
            return cgst.add(sgst).add(igst);
        }
    }

    private GstCalculator() {
    }

    public static LineTax calculateLine(BigDecimal quantity, BigDecimal unitPrice, BigDecimal gstRate, boolean sameState) {
        BigDecimal amount = quantity.multiply(unitPrice).setScale(PAISE, RoundingMode.HALF_UP);
        BigDecimal zero = BigDecimal.ZERO.setScale(PAISE);

        if (sameState) {
            BigDecimal half = percentOf(amount, gstRate.divide(TWO));
            return new LineTax(amount, half, half, zero);
        }
        return new LineTax(amount, zero, zero, percentOf(amount, gstRate));
    }

    /** amount x rate / 100, rounded to the paisa. Multiplying first keeps it exact until the one rounding. */
    private static BigDecimal percentOf(BigDecimal amount, BigDecimal rate) {
        return amount.multiply(rate).divide(HUNDRED, PAISE, RoundingMode.HALF_UP);
    }
}
