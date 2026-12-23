package com.finbooks.invoice.pdf;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.finbooks.invoice.InvoiceLineResponse;
import com.finbooks.invoice.InvoiceResponse;
import com.finbooks.invoice.InvoiceStatus;

/**
 * Draws an invoice as an A4 PDF, laid out like the invoice page in the app.
 *
 * It takes the same InvoiceResponse the API returns, so every figure on paper is one the
 * backend already calculated and stored: nothing is worked out again here.
 * OpenPDF builds the page from tables (PdfPTable) and text (Phrase, Paragraph), much like HTML.
 */
@Component
public class InvoicePdfRenderer {

    // India's time zone, for the date an invoice was voided (stored as an instant in UTC).
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private static final Color GREY = new Color(100, 116, 139);    // Tailwind slate-500, as on screen
    private static final Color LINE = new Color(226, 232, 240);    // slate-200
    private static final Color RED = new Color(185, 28, 28);       // red-700

    private final Font regular;
    private final Font bold;
    private final Font small;
    private final Font label;
    private final Font title;
    private final Font heading;
    private final Font voidFont;

    /**
     * The fonts are read once, when Spring creates this bean. The 14 fonts every PDF reader
     * has built in cannot draw ₹, so Noto Sans is embedded in each file (only the characters used).
     */
    public InvoicePdfRenderer() {
        BaseFont sans = loadFont("fonts/NotoSans-Regular.ttf");
        BaseFont sansBold = loadFont("fonts/NotoSans-Bold.ttf");
        regular = new Font(sans, 9);
        bold = new Font(sansBold, 9);
        small = new Font(sans, 8, Font.NORMAL, GREY);
        label = new Font(sansBold, 7.5f, Font.NORMAL, GREY);
        title = new Font(sansBold, 16, Font.NORMAL, new Color(51, 65, 85));
        heading = new Font(sansBold, 13);
        voidFont = new Font(sansBold, 11, Font.NORMAL, RED);
    }

    private static BaseFont loadFont(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            // IDENTITY_H: Unicode text, so any character in the font (₹ included) can be drawn.
            return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, in.readAllBytes(), null);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load font " + path, e);
        }
    }

    public byte[] render(InvoiceResponse invoice) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 40, 40, 40, 40);
        PdfWriter.getInstance(document, out);
        document.addTitle("Invoice " + invoice.invoiceNumber());
        document.addAuthor(invoice.organizationName());
        document.open();

        if (invoice.status() == InvoiceStatus.VOID) {
            document.add(voidBanner(invoice));
        }
        document.add(header(invoice));
        document.add(billTo(invoice));
        document.add(lines(invoice));
        document.add(totals(invoice));

        Paragraph words = new Paragraph();
        words.setSpacingBefore(10);
        words.add(new Phrase("Amount in words: ", label));
        words.add(new Phrase(AmountInWords.of(invoice.total()), regular));
        document.add(words);

        if (invoice.notes() != null) {
            Paragraph notes = new Paragraph();
            notes.setSpacingBefore(14);
            notes.add(new Phrase("NOTES\n", label));
            notes.add(new Phrase(invoice.notes(), regular));
            document.add(notes);
        }

        Paragraph footer = new Paragraph("This is a computer-generated invoice.", small);
        footer.setSpacingBefore(24);
        footer.setAlignment(Element.ALIGN_CENTER);
        document.add(footer);

        document.close();
        return out.toByteArray();
    }

    // --- sections ---

    private PdfPTable voidBanner(InvoiceResponse invoice) {
        LocalDate voidedOn = invoice.voidedAt().atZone(INDIA).toLocalDate();
        PdfPCell cell = new PdfPCell(new Phrase("VOID · CANCELLED ON " + DATE.format(voidedOn).toUpperCase(), voidFont));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setBorderColor(RED);
        cell.setBackgroundColor(new Color(254, 242, 242));
        cell.setPadding(6);
        PdfPTable table = fullWidth(1);
        table.addCell(cell);
        table.setSpacingAfter(16);
        return table;
    }

    private PdfPTable header(InvoiceResponse invoice) {
        PdfPTable table = fullWidth(2);

        PdfPCell seller = plain();
        seller.addElement(new Paragraph(invoice.organizationName(), heading));
        seller.addElement(new Paragraph(invoice.organizationGstin() != null
                ? "GSTIN " + invoice.organizationGstin() : "Not registered for GST", regular));
        seller.addElement(new Paragraph("State: " + GstStates.label(invoice.organizationStateCode()), regular));
        table.addCell(seller);

        PdfPCell details = plain();
        Paragraph kind = new Paragraph(invoice.organizationGstin() != null ? "TAX INVOICE" : "INVOICE", title);
        kind.setAlignment(Element.ALIGN_RIGHT);
        kind.setSpacingAfter(6);
        details.addElement(kind);
        PdfPTable facts = new PdfPTable(new float[] {3, 2});
        facts.setWidthPercentage(100);
        fact(facts, "Invoice no.", invoice.invoiceNumber(), bold);
        fact(facts, "Invoice date", DATE.format(invoice.invoiceDate()), regular);
        fact(facts, "Due date", DATE.format(invoice.dueDate()), regular);
        details.addElement(facts);
        table.addCell(details);

        table.setSpacingAfter(20);
        return table;
    }

    private void fact(PdfPTable facts, String name, String value, Font font) {
        PdfPCell nameCell = plain(new Phrase(name, small));
        nameCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        PdfPCell valueCell = plain(new Phrase(value, font));
        valueCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        facts.addCell(nameCell);
        facts.addCell(valueCell);
    }

    private PdfPTable billTo(InvoiceResponse invoice) {
        PdfPTable table = fullWidth(2);

        PdfPCell customer = plain();
        customer.addElement(new Paragraph("BILL TO", label));
        customer.addElement(new Paragraph(invoice.customerName(), bold));
        addIfPresent(customer, invoice.billingAddressLine1());
        addIfPresent(customer, invoice.billingAddressLine2());
        String cityLine = String.join(" ", nonBlank(invoice.billingCity(), invoice.billingPostalCode()));
        addIfPresent(customer, cityLine);
        if (invoice.customerGstin() != null) {
            customer.addElement(new Paragraph("GSTIN " + invoice.customerGstin(), regular));
        }
        table.addCell(customer);

        PdfPCell supply = plain();
        Paragraph supplyLabel = new Paragraph("PLACE OF SUPPLY", label);
        supplyLabel.setAlignment(Element.ALIGN_RIGHT);
        Paragraph supplyState = new Paragraph(GstStates.label(invoice.placeOfSupply()), regular);
        supplyState.setAlignment(Element.ALIGN_RIGHT);
        supply.addElement(supplyLabel);
        supply.addElement(supplyState);
        table.addCell(supply);

        table.setSpacingAfter(16);
        return table;
    }

    private PdfPTable lines(InvoiceResponse invoice) {
        // The backend charged either CGST + SGST or IGST: print only the columns in use.
        boolean intraState = invoice.lines().stream().anyMatch(line -> line.cgstAmount().signum() > 0);
        boolean interState = invoice.lines().stream().anyMatch(line -> line.igstAmount().signum() > 0);

        List<String> headings = new ArrayList<>(List.of("#", "ITEM", "HSN/SAC", "QTY", "RATE", "GST"));
        List<Float> widths = new ArrayList<>(List.of(0.4f, 3.6f, 1.1f, 1.1f, 1.6f, 0.7f));
        if (intraState) {
            headings.addAll(List.of("CGST", "SGST"));
            widths.addAll(List.of(1.4f, 1.4f));
        }
        if (interState) {
            headings.add("IGST");
            widths.add(1.4f);
        }
        headings.add("AMOUNT");
        widths.add(1.7f);

        float[] columnWidths = new float[widths.size()];
        for (int i = 0; i < widths.size(); i++) {
            columnWidths[i] = widths.get(i);
        }
        PdfPTable table = new PdfPTable(columnWidths);
        table.setWidthPercentage(100);
        table.setHeaderRows(1); // repeat the headings if the lines run onto a second page

        for (int i = 0; i < headings.size(); i++) {
            PdfPCell cell = new PdfPCell(new Phrase(headings.get(i), label));
            cell.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            cell.setBorderColor(LINE);
            cell.setPaddingBottom(5);
            if (i >= 3) cell.setHorizontalAlignment(Element.ALIGN_RIGHT); // numbers line up on the right
            table.addCell(cell);
        }

        for (InvoiceLineResponse line : invoice.lines()) {
            table.addCell(row(new Phrase(String.valueOf(line.lineNumber()), small), false));
            Phrase item = new Phrase(line.name(), regular);
            if (line.description() != null) {
                item.add(new Phrase("\n" + line.description(), small));
            }
            table.addCell(row(item, false));
            table.addCell(row(new Phrase(line.hsnSacCode() == null ? "—" : line.hsnSacCode(), regular), false));
            String quantity = line.quantity().stripTrailingZeros().toPlainString()
                    + (line.unit() == null ? "" : " " + line.unit());
            table.addCell(row(new Phrase(quantity, regular), true));
            table.addCell(money(line.unitPrice()));
            table.addCell(row(new Phrase(percent(line.gstRate()), regular), true));
            if (intraState) {
                table.addCell(money(line.cgstAmount()));
                table.addCell(money(line.sgstAmount()));
            }
            if (interState) {
                table.addCell(money(line.igstAmount()));
            }
            table.addCell(money(line.amount()));
        }
        table.setSpacingAfter(10);
        return table;
    }

    private PdfPTable totals(InvoiceResponse invoice) {
        PdfPTable table = new PdfPTable(new float[] {1, 1});
        table.setWidthPercentage(40);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);

        total(table, "Subtotal", invoice.subtotal(), regular);
        if (invoice.cgstAmount().signum() > 0 || invoice.sgstAmount().signum() > 0) {
            total(table, "CGST", invoice.cgstAmount(), regular);
            total(table, "SGST", invoice.sgstAmount(), regular);
        } else if (invoice.igstAmount().signum() > 0) {
            total(table, "IGST", invoice.igstAmount(), regular);
        }

        Font totalFont = new Font(bold.getBaseFont(), 11);
        PdfPCell name = new PdfPCell(new Phrase("Total", totalFont));
        PdfPCell amount = new PdfPCell(new Phrase(IndianRupees.format(invoice.total()), totalFont));
        for (PdfPCell cell : List.of(name, amount)) {
            cell.setBorder(Rectangle.TOP);
            cell.setBorderColor(LINE);
            cell.setPaddingTop(6);
        }
        amount.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(name);
        table.addCell(amount);

        // Once money has come in, show what is still owed.
        if (invoice.amountPaid().signum() > 0) {
            total(table, "Amount paid", invoice.amountPaid(), regular);
            total(table, "Balance due", invoice.balanceDue(), bold);
        }
        return table;
    }

    private void total(PdfPTable table, String name, BigDecimal amount, Font font) {
        table.addCell(plain(new Phrase(name, small)));
        PdfPCell value = plain(new Phrase(IndianRupees.format(amount), font));
        value.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(value);
    }

    // --- small helpers ---

    private static PdfPTable fullWidth(int columns) {
        PdfPTable table = new PdfPTable(columns);
        table.setWidthPercentage(100);
        return table;
    }

    /** A cell with no border, for layout only. */
    private static PdfPCell plain() {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        return cell;
    }

    private static PdfPCell plain(Phrase phrase) {
        PdfPCell cell = new PdfPCell(phrase);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingBottom(3);
        return cell;
    }

    /** A cell of the lines table: a thin line underneath, numbers on the right. */
    private PdfPCell row(Phrase phrase, boolean number) {
        PdfPCell cell = new PdfPCell(phrase);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(LINE);
        cell.setPaddingTop(5);
        cell.setPaddingBottom(6);
        if (number) cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        return cell;
    }

    private PdfPCell money(BigDecimal amount) {
        return row(new Phrase(IndianRupees.format(amount), regular), true);
    }

    private static String percent(BigDecimal rate) {
        return rate.stripTrailingZeros().toPlainString() + "%";
    }

    private void addIfPresent(PdfPCell cell, String text) {
        if (text != null && !text.isBlank()) {
            cell.addElement(new Paragraph(text, regular));
        }
    }

    private static List<String> nonBlank(String... values) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) result.add(value);
        }
        return result;
    }
}
