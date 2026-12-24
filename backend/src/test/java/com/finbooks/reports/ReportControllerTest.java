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

import com.finbooks.reports.ReportModels.CustomerSales;
import com.finbooks.reports.ReportModels.SalesByCustomerResponse;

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
        BigDecimal hundred = new BigDecimal("100.00");
        when(reportService.salesByCustomer(from, to)).thenReturn(new SalesByCustomerResponse(from, to, List.of(),
                new CustomerSales(null, null, 1, hundred, BigDecimal.ZERO, hundred)));

        MvcTestResult result = mvc.get().uri("/api/reports/sales-by-customer?from=2026-04-01&to=2027-03-31").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.from").isEqualTo("2026-04-01");
        assertThat(result).bodyJson().extractingPath("$.totals.sales").isEqualTo(100.00);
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
