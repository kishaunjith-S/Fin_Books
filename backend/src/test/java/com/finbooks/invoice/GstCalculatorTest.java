package com.finbooks.invoice;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** The GST maths, with no Spring and no database: plain inputs, plain outputs. */
class GstCalculatorTest {

    private static GstCalculator.LineTax calc(String quantity, String unitPrice, String rate, boolean sameState) {
        return GstCalculator.calculateLine(
                new BigDecimal(quantity), new BigDecimal(unitPrice), new BigDecimal(rate), sameState);
    }

    @Test
    void sameStateSplitsTheRateIntoCgstAndSgst() {
        GstCalculator.LineTax tax = calc("2", "1250.00", "18", true);

        assertThat(tax.amount()).isEqualByComparingTo("2500.00");
        assertThat(tax.cgst()).isEqualByComparingTo("225.00");   // 9% of 2500
        assertThat(tax.sgst()).isEqualByComparingTo("225.00");   // 9% of 2500
        assertThat(tax.igst()).isEqualByComparingTo("0");
    }

    @Test
    void differentStateChargesTheWholeRateAsIgst() {
        GstCalculator.LineTax tax = calc("2", "1250.00", "18", false);

        assertThat(tax.igst()).isEqualByComparingTo("450.00");
        assertThat(tax.cgst()).isEqualByComparingTo("0");
        assertThat(tax.sgst()).isEqualByComparingTo("0");
    }

    @Test
    void amountIsRoundedHalfUpToThePaisa() {
        // 1.5 kg x 33.33 = 49.995 -> 50.00
        assertThat(calc("1.5", "33.33", "0", true).amount()).isEqualByComparingTo("50.00");
        // 0.333 hrs x 100.00 = 33.300 -> 33.30
        assertThat(calc("0.333", "100.00", "0", true).amount()).isEqualByComparingTo("33.30");
    }

    @Test
    void everyResultHasExactlyTwoDecimals() {
        GstCalculator.LineTax tax = calc("3", "10", "5", true);

        assertThat(tax.amount()).hasToString("30.00");
        assertThat(tax.cgst()).hasToString("0.75");
        assertThat(tax.igst()).hasToString("0.00");
    }

    @Test
    void zeroRateMeansNoTax() {
        GstCalculator.LineTax tax = calc("1", "999.99", "0", false);

        assertThat(tax.igst()).isEqualByComparingTo("0");
        assertThat(tax.amount()).isEqualByComparingTo("999.99");
    }

    @Test
    void fractionalRatesWork() {
        // 0.25% (rough diamonds) on 1,00,000.00 = 250.00, split 125.00 + 125.00
        GstCalculator.LineTax tax = calc("1", "100000.00", "0.25", true);

        assertThat(tax.cgst()).isEqualByComparingTo("125.00");
        assertThat(tax.sgst()).isEqualByComparingTo("125.00");
    }

    @Test
    void eachHalfIsRoundedOnItsOwn() {
        // 5% of 0.10 = 0.005. As IGST it rounds to 0.01; split in two, each half
        // (0.0025) rounds to 0.00. Real GST software shows the same difference.
        assertThat(calc("1", "0.10", "5", false).igst()).isEqualByComparingTo("0.01");
        GstCalculator.LineTax split = calc("1", "0.10", "5", true);
        assertThat(split.cgst().add(split.sgst())).isEqualByComparingTo("0.00");
    }
}
