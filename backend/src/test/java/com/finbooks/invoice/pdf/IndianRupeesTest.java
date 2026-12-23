package com.finbooks.invoice.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class IndianRupeesTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            0           | ₹0.00
            0.1         | ₹0.10
            999         | ₹999.00
            1000        | ₹1,000.00
            99999.99    | ₹99,999.99
            100000      | ₹1,00,000.00
            295295      | ₹2,95,295.00
            10000000    | ₹1,00,00,000.00
            -1250.5     | -₹1,250.50
            """)
    void groupsDigitsTheIndianWay(String amount, String formatted) {
        assertThat(IndianRupees.format(new BigDecimal(amount))).isEqualTo(formatted);
    }
}
