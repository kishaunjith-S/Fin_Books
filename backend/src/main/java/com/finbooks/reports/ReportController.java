package com.finbooks.reports;

import java.time.LocalDate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.finbooks.reports.ReportModels.AgingResponse;
import com.finbooks.reports.ReportModels.DashboardResponse;
import com.finbooks.reports.ReportModels.GstSummaryResponse;
import com.finbooks.reports.ReportModels.ProfitAndLossResponse;
import com.finbooks.reports.ReportModels.SalesByCustomerResponse;
import com.finbooks.reports.ReportModels.SalesByItemResponse;

/**
 * Read-only figures. All GET, so every member of the organization (viewers too) may call them.
 * Dates are ISO (2026-04-01); both ends of a period are included.
 */
@RestController
@RequestMapping("/api")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return reportService.dashboard();
    }

    @GetMapping("/reports/profit-and-loss")
    public ProfitAndLossResponse profitAndLoss(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return reportService.profitAndLoss(from, to);
    }

    @GetMapping("/reports/receivables-aging")
    public AgingResponse receivablesAging() {
        return reportService.receivablesAging();
    }

    @GetMapping("/reports/sales-by-customer")
    public SalesByCustomerResponse salesByCustomer(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return reportService.salesByCustomer(from, to);
    }

    @GetMapping("/reports/sales-by-item")
    public SalesByItemResponse salesByItem(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return reportService.salesByItem(from, to);
    }

    @GetMapping("/reports/gst-summary")
    public GstSummaryResponse gstSummary(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return reportService.gstSummary(from, to);
    }
}
