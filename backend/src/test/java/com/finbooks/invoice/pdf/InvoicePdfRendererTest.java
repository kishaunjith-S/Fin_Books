package com.finbooks.invoice.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import com.finbooks.invoice.InvoiceLineResponse;
import com.finbooks.invoice.InvoiceResponse;
import com.finbooks.invoice.InvoiceStatus;

/**
 * Renders real PDFs and reads their text back with OpenPDF's own text extractor.
 * No Spring and no database: the renderer only needs an InvoiceResponse.
 */
class InvoicePdfRendererTest {

    private final InvoicePdfRenderer renderer = new InvoicePdfRenderer();

    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    /** INV-000003 as it was issued in the browser check: Karnataka seller, supply to Maharashtra. */
    private static InvoiceResponse interState(InvoiceStatus status, Instant voidedAt) {
        List<InvoiceLineResponse> lines = List.of(
                new InvoiceLineResponse(1L, 1, 97L, "Website Design", "Five-page site", "9983", "project",
                        new BigDecimal("2.000"), money("125000.00"), money("18.00"), money("250000.00"),
                        money("0.00"), money("0.00"), money("45000.00")),
                new InvoiceLineResponse(2L, 2, null, "Courier charges", null, null, null,
                        new BigDecimal("1.000"), money("250.00"), money("18.00"), money("250.00"),
                        money("0.00"), money("0.00"), money("45.00")));
        return new InvoiceResponse(117L, "INV-000003", status, DEC_23, DEC_23.plusDays(45), 75L,
                "Acme Private Limited", "29ABCDE1234F1Z5", "12 MG Road", null, "Bengaluru", "560001",
                "Demo Company", "29AAAAA0000A1Z5", "29", "27",
                money("250250.00"), money("0.00"), money("0.00"), money("45045.00"), money("295295.00"),
                money("0.00"), money("295295.00"), "Thank you for your business.", lines,
                Instant.parse("2026-12-23T06:00:00Z"), voidedAt, Instant.now(), Instant.now());
    }

    private static String text(byte[] pdf) throws IOException {
        try (PdfReader reader = new PdfReader(pdf)) {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        }
    }

    @Test
    void writesAValidPdfWithTheInvoiceDetails() throws IOException {
        byte[] pdf = renderer.render(interState(InvoiceStatus.ISSUED, null));

        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-"); // every PDF file starts like this
        String text = text(pdf);
        assertThat(text).contains("TAX INVOICE", "INV-000003", "23 Dec 2026", "06 Feb 2027");
        assertThat(text).contains("Demo Company", "GSTIN 29AAAAA0000A1Z5", "29 – Karnataka");
        assertThat(text).contains("Acme Private Limited", "12 MG Road", "Bengaluru 560001", "GSTIN 29ABCDE1234F1Z5");
        assertThat(text).contains("27 – Maharashtra");
        assertThat(text).contains("Website Design", "Five-page site", "9983", "2 project", "Courier charges");
        assertThat(text).contains("Thank you for your business.");
        assertThat(text).doesNotContain("VOID");
    }

    @Test
    void printsRupeesWithIndianGroupingAndTheAmountInWords() throws IOException {
        String text = text(renderer.render(interState(InvoiceStatus.ISSUED, null)));

        // The ₹ sign only survives because the embedded font has it.
        assertThat(text).contains("₹1,25,000.00", "₹45,045.00", "₹2,95,295.00");
        assertThat(text).contains("Rupees Two Lakh Ninety-Five Thousand Two Hundred Ninety-Five Only");
    }

    @Test
    void showsOnlyTheTaxColumnsInUse() throws IOException {
        String text = text(renderer.render(interState(InvoiceStatus.ISSUED, null)));

        assertThat(text).contains("IGST").doesNotContain("CGST").doesNotContain("SGST");
    }

    @Test
    void sameStateInvoiceShowsCgstAndSgstColumns() throws IOException {
        InvoiceResponse issued = interState(InvoiceStatus.ISSUED, null);
        List<InvoiceLineResponse> intra = List.of(new InvoiceLineResponse(1L, 1, 5L, "Ball Pen", null, "9608", "pcs",
                new BigDecimal("100.000"), money("12.50"), money("18.00"), money("1250.00"),
                money("112.50"), money("112.50"), money("0.00")));
        InvoiceResponse sameState = new InvoiceResponse(issued.id(), issued.invoiceNumber(), issued.status(),
                issued.invoiceDate(), issued.dueDate(), issued.customerId(), issued.customerName(), null,
                null, null, null, null, "Demo Company", "29AAAAA0000A1Z5", "29", "29",
                money("1250.00"), money("112.50"), money("112.50"), money("0.00"), money("1475.00"),
                money("0.00"), money("1475.00"), null, intra,
                issued.issuedAt(), null, issued.createdAt(), issued.updatedAt());

        String text = text(renderer.render(sameState));

        assertThat(text).contains("CGST", "SGST", "₹112.50", "₹1,475.00", "100 pcs").doesNotContain("IGST");
        assertThat(text).contains("Rupees One Thousand Four Hundred Seventy-Five Only");
    }

    @Test
    void partlyPaidInvoiceShowsTheBalanceDue() throws IOException {
        InvoiceResponse issued = interState(InvoiceStatus.ISSUED, null);
        InvoiceResponse partlyPaid = new InvoiceResponse(issued.id(), issued.invoiceNumber(),
                InvoiceStatus.PARTIALLY_PAID, issued.invoiceDate(), issued.dueDate(), issued.customerId(),
                issued.customerName(), issued.customerGstin(), null, null, null, null, issued.organizationName(),
                issued.organizationGstin(), issued.organizationStateCode(), issued.placeOfSupply(),
                issued.subtotal(), issued.cgstAmount(), issued.sgstAmount(), issued.igstAmount(), issued.total(),
                money("95295.00"), money("200000.00"), null, issued.lines(),
                issued.issuedAt(), null, issued.createdAt(), issued.updatedAt());

        String text = text(renderer.render(partlyPaid));

        assertThat(text).contains("Amount paid", "₹95,295.00", "Balance due", "₹2,00,000.00");
        assertThat(text(renderer.render(issued))).doesNotContain("Balance due"); // nothing paid yet
    }

    @Test
    void voidInvoiceIsStampedWithTheDateItWasVoidedInIndia() throws IOException {
        // 20:00 UTC on 23 Dec is already 01:30 on 24 Dec in India.
        String text = text(renderer.render(interState(InvoiceStatus.VOID, Instant.parse("2026-12-23T20:00:00Z"))));

        assertThat(text).contains("VOID · CANCELLED ON 24 DEC 2026");
    }

    @Test
    void unregisteredSellerPrintsAPlainInvoice() throws IOException {
        InvoiceResponse issued = interState(InvoiceStatus.ISSUED, null);
        List<InvoiceLineResponse> untaxed = List.of(new InvoiceLineResponse(1L, 1, null, "Consulting", null, null, "hrs",
                new BigDecimal("2.500"), money("1000.00"), money("0.00"), money("2500.00"),
                money("0.00"), money("0.00"), money("0.00")));
        InvoiceResponse plain = new InvoiceResponse(issued.id(), issued.invoiceNumber(), issued.status(),
                issued.invoiceDate(), issued.dueDate(), issued.customerId(), issued.customerName(), null,
                null, null, null, null, "Demo Company", null, "29", "29",
                money("2500.00"), money("0.00"), money("0.00"), money("0.00"), money("2500.00"),
                money("0.00"), money("2500.00"), null, untaxed,
                issued.issuedAt(), null, issued.createdAt(), issued.updatedAt());

        String text = text(renderer.render(plain));

        assertThat(text).contains("INVOICE", "Not registered for GST", "2.5 hrs", "0%", "₹2,500.00");
        assertThat(text).doesNotContain("TAX INVOICE").doesNotContain("IGST").doesNotContain("CGST");
    }
}
