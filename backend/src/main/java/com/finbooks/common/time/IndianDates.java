package com.finbooks.common.time;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;

/** Business dates are Indian dates: "today" at 00:30 in Mumbai is not yesterday. */
public final class IndianDates {

    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private IndianDates() {
    }

    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(INDIA));
    }

    /** India's financial year starts on 1 April: 15 March 2027 is in the year from 1 April 2026. */
    public static LocalDate financialYearStart(LocalDate date) {
        int year = date.getMonthValue() >= Month.APRIL.getValue() ? date.getYear() : date.getYear() - 1;
        return LocalDate.of(year, Month.APRIL, 1);
    }
}
