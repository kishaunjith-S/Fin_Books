package com.finbooks.invoice.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/** Plain unit tests: amounts in words, Indian numbering (thousand, lakh, crore). */
class AmountInWordsTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            0.00          | Rupees Zero Only
            1             | Rupees One Only
            15            | Rupees Fifteen Only
            21            | Rupees Twenty-One Only
            100           | Rupees One Hundred Only
            1000          | Rupees One Thousand Only
            99999         | Rupees Ninety-Nine Thousand Nine Hundred Ninety-Nine Only
            100000        | Rupees One Lakh Only
            295295.00     | Rupees Two Lakh Ninety-Five Thousand Two Hundred Ninety-Five Only
            9999999       | Rupees Ninety-Nine Lakh Ninety-Nine Thousand Nine Hundred Ninety-Nine Only
            10000000      | Rupees One Crore Only
            12.50         | Rupees Twelve and Fifty Paise Only
            0.05          | Rupees Zero and Five Paise Only
            1475.00       | Rupees One Thousand Four Hundred Seventy-Five Only
            """)
    void writesTheAmountTheIndianWay(String amount, String words) {
        assertThat(AmountInWords.of(new BigDecimal(amount))).isEqualTo(words);
    }

    @Test
    void crorePartAboveNinetyNineIsItselfWrittenInLakhsAndThousands() {
        // The largest amount the database can hold, NUMERIC(15,2).
        assertThat(AmountInWords.of(new BigDecimal("9999999999999.99"))).isEqualTo(
                "Rupees Nine Lakh Ninety-Nine Thousand Nine Hundred Ninety-Nine Crore "
                        + "Ninety-Nine Lakh Ninety-Nine Thousand Nine Hundred Ninety-Nine "
                        + "and Ninety-Nine Paise Only");
    }

    @Test
    void negativeOrUnroundedAmountsAreRefused() {
        assertThatThrownBy(() -> AmountInWords.of(new BigDecimal("-1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AmountInWords.of(new BigDecimal("1.005")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
