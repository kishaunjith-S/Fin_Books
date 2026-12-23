package com.finbooks.reports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.finbooks.reports.ReportModels.ProfitAndLossResponse;

/** Web-layer tests for the report endpoints: query parameters and the JSON shape. */
@WebMvcTest(ReportController.class)
// Web layer only: security filters are left out here and tested with the whole app in security/.
@AutoConfigureMockMvc(addFilters = false)
class ReportControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ReportService reportService;

    @Test
    void datesAreReadFromTheQueryString() {
        LocalDate from = LocalDate.of(2026, 4, 1);
        LocalDate to = LocalDate.of(2027, 3, 31);
        when(reportService.profitAndLoss(from, to)).thenReturn(new ProfitAndLossResponse(from, to,
                new BigDecimal("100.00"), List.of(), new BigDecimal("0.00"), new BigDecimal("100.00")));

        MvcTestResult result = mvc.get().uri("/api/reports/profit-and-loss?from=2026-04-01&to=2027-03-31").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.from").isEqualTo("2026-04-01");
        assertThat(result).bodyJson().extractingPath("$.profit").isEqualTo(100.00);
    }

    @Test
    void missingOrUnreadableDatesAre400() {
        assertThat(mvc.get().uri("/api/reports/gst-summary?from=2026-04-01").exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri("/api/reports/sales-by-item?from=1-4-2026&to=2027-03-31").exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(reportService);
    }
}
