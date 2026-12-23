package com.finbooks.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.response.PageResponse;

/** Web-layer tests: URLs, status codes, JSON (dates, nested lines), validation. Service is mocked. */
@WebMvcTest(InvoiceController.class)
// Web layer only: security filters are left out here and tested with the whole app in security/.
@AutoConfigureMockMvc(addFilters = false)
class InvoiceControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private InvoiceService invoiceService;

    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);

    private final InvoiceResponse draft = new InvoiceResponse(
            12L, null, InvoiceStatus.DRAFT, DEC_23, DEC_23.plusDays(30), 75L, "Acme Private Limited",
            null, null, null, "Bengaluru", null, "Demo Company", "29AAAAA0000A1Z5", "29", "29",
            new BigDecimal("1250.00"), new BigDecimal("112.50"), new BigDecimal("112.50"), new BigDecimal("0.00"),
            new BigDecimal("1475.00"), new BigDecimal("0.00"), new BigDecimal("1475.00"), null,
            List.of(new InvoiceLineResponse(1L, 1, 5L, "Ball Pen", null, "9608", "pcs", new BigDecimal("100.000"),
                    new BigDecimal("12.50"), new BigDecimal("18.00"), new BigDecimal("1250.00"),
                    new BigDecimal("112.50"), new BigDecimal("112.50"), new BigDecimal("0.00"))),
            null, null,
            Instant.parse("2026-12-23T00:00:00Z"), Instant.parse("2026-12-23T00:00:00Z"));

    @Test
    void createReturns201WithDatesAsIsoTextAndNestedLines() {
        when(invoiceService.createInvoice(any())).thenReturn(draft);

        MvcTestResult result = mvc.post().uri("/api/invoices")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId": 75, "invoiceDate": "2026-12-23",
                         "lines": [{"itemId": 5, "quantity": 100}]}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/invoices/12");
        assertThat(result).bodyJson().extractingPath("$.dueDate").isEqualTo("2027-01-22");
        assertThat(result).bodyJson().extractingPath("$.lines[0].cgstAmount").isEqualTo(112.50);
        assertThat(result).bodyJson().extractingPath("$.total").isEqualTo(1475.00);

        ArgumentCaptor<InvoiceRequest> sent = ArgumentCaptor.forClass(InvoiceRequest.class);
        verify(invoiceService).createInvoice(sent.capture());
        assertThat(sent.getValue().invoiceDate()).isEqualTo(DEC_23);
        assertThat(sent.getValue().lines().getFirst().itemId()).isEqualTo(5L);
    }

    @Test
    void previewReturns200WithoutALocationBecauseNothingIsCreated() {
        when(invoiceService.previewInvoice(any())).thenReturn(draft);

        MvcTestResult result = mvc.post().uri("/api/invoices/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId": 75, "invoiceDate": "2026-12-23",
                         "lines": [{"itemId": 5, "quantity": 100}]}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK).doesNotContainHeader("Location");
        assertThat(result).bodyJson().extractingPath("$.total").isEqualTo(1475.00);
        verify(invoiceService, never()).createInvoice(any());
    }

    @Test
    void previewIsValidatedLikeSaving() {
        MvcTestResult result = mvc.post().uri("/api/invoices/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId": 75, "invoiceDate": "2026-12-23",
                         "lines": [{"itemId": 5, "quantity": 0}]}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors['lines[0].quantity']")
                .isEqualTo("must be greater than 0");
        verify(invoiceService, never()).previewInvoice(any());
    }

    @Test
    void pdfIsSentAsAnAttachmentNamedAfterTheInvoice() {
        byte[] bytes = "%PDF-1.4 test".getBytes();
        when(invoiceService.getInvoicePdf(12L)).thenReturn(new InvoicePdf("INV-000003.pdf", bytes));

        MvcTestResult result = mvc.get().uri("/api/invoices/12/pdf").exchange();

        assertThat(result).hasStatus(HttpStatus.OK).hasContentType(MediaType.APPLICATION_PDF);
        assertThat(result).hasHeader("Content-Disposition", "attachment; filename=\"INV-000003.pdf\"");
        assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(bytes);
    }

    @Test
    void pdfOfADraftReturns409() {
        when(invoiceService.getInvoicePdf(12L))
                .thenThrow(new ConflictException("This invoice is a draft; issue it first to download it as a PDF"));

        MvcTestResult result = mvc.get().uri("/api/invoices/12/pdf").exchange();

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .isEqualTo("This invoice is a draft; issue it first to download it as a PDF");
    }

    @Test
    void invalidLinesAreReportedByTheirPosition() {
        MvcTestResult result = mvc.post().uri("/api/invoices")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId": 75, "invoiceDate": "2026-12-23",
                         "lines": [{"itemId": 5, "quantity": 1}, {"itemId": 5, "quantity": 0}]}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors['lines[1].quantity']")
                .isEqualTo("must be greater than 0");
        verify(invoiceService, never()).createInvoice(any());
    }

    @Test
    void invoiceNeedsACustomerADateAndAtLeastOneLine() {
        MvcTestResult result = mvc.post().uri("/api/invoices")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lines\": []}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.customerId").isEqualTo("must not be null");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.invoiceDate").isEqualTo("must not be null");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.lines").isEqualTo("must not be empty");
    }

    @Test
    void listIsNewestFirstByDefault() {
        when(invoiceService.listInvoices(isNull(), eq(InvoiceStatus.DRAFT), eq(75L), eq(false), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        MvcTestResult result = mvc.get().uri("/api/invoices?status=DRAFT&customerId=75").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(invoiceService).listInvoices(isNull(), eq(InvoiceStatus.DRAFT), eq(75L), eq(false), pageable.capture());
        assertThat(pageable.getValue().getSort().getOrderFor("invoiceDate").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void changingAnIssuedInvoiceReturns409() {
        when(invoiceService.updateInvoice(eq(12L), any()))
                .thenThrow(new ConflictException("Invoice INV-000001 is ISSUED; only draft invoices can be changed or deleted"));

        MvcTestResult result = mvc.put().uri("/api/invoices/12")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId": 75, "invoiceDate": "2026-12-23", "lines": [{"itemId": 5, "quantity": 1}]}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void issueReturnsTheNumberedInvoice() {
        InvoiceResponse issued = new InvoiceResponse(draft.id(), "INV-000001", InvoiceStatus.ISSUED,
                draft.invoiceDate(), draft.dueDate(), draft.customerId(), draft.customerName(), null, null, null,
                null, null, draft.organizationName(), draft.organizationGstin(), draft.organizationStateCode(), draft.placeOfSupply(), draft.subtotal(), draft.cgstAmount(), draft.sgstAmount(),
                draft.igstAmount(), draft.total(), draft.amountPaid(), draft.balanceDue(), null, draft.lines(),
                Instant.parse("2026-12-23T10:00:00Z"), null, draft.createdAt(), draft.updatedAt());
        when(invoiceService.issueInvoice(12L)).thenReturn(issued);

        MvcTestResult result = mvc.post().uri("/api/invoices/12/issue").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.invoiceNumber").isEqualTo("INV-000001");
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("ISSUED");
    }

    @Test
    void voidingADraftReturns409() {
        when(invoiceService.voidInvoice(12L))
                .thenThrow(new ConflictException("Only issued invoices can be voided; this invoice is a draft; delete it instead"));

        MvcTestResult result = mvc.post().uri("/api/invoices/12/void").exchange();

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void deleteReturns204() {
        MvcTestResult result = mvc.delete().uri("/api/invoices/12").exchange();

        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
        verify(invoiceService).deleteInvoice(12L);
    }
}
