package com.finbooks.invoice;

import java.math.BigDecimal;

import com.finbooks.item.Item;
import com.finbooks.tax.GstCalculator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One line of an invoice, mapped to "invoice_items" (V6__create_invoices.sql).
 * Called InvoiceLine in Java so it is not confused with Item, the product it may point to.
 * The name, codes, price and rate are copies: they stay as invoiced if the item changes.
 */
@Entity
@Table(name = "invoice_items")
public class InvoiceLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The owning side of the relationship: this column holds the foreign key.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @Column(name = "line_number", nullable = false)
    private short lineNumber;

    // NULL for a one-off line that is not a saved item.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id")
    private Item item;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "hsn_sac_code", length = 8)
    private String hsnSacCode;

    @Column(name = "unit", length = 20)
    private String unit;

    @Column(name = "quantity", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    @Column(name = "unit_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "gst_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal gstRate;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "cgst_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal cgstAmount;

    @Column(name = "sgst_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal sgstAmount;

    @Column(name = "igst_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal igstAmount;

    /** For Hibernate only. */
    protected InvoiceLine() {
    }

    /** A line before it is attached to an invoice; amounts are filled in by Invoice.replaceLines. */
    public InvoiceLine(Item item, String name, String description, String hsnSacCode, String unit,
            BigDecimal quantity, BigDecimal unitPrice, BigDecimal gstRate) {
        this.item = item;
        this.name = name;
        this.description = description;
        this.hsnSacCode = hsnSacCode;
        this.unit = unit;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.gstRate = gstRate;
    }

    /**
     * Called only by Invoice: links the line and works out its amount and tax.
     * An unregistered seller charges no GST, so the line's rate becomes 0 (the rate
     * stored is always the rate actually charged).
     */
    void attach(Invoice invoice, short lineNumber, boolean sameState, boolean gstRegistered) {
        this.invoice = invoice;
        this.lineNumber = lineNumber;
        if (!gstRegistered) {
            this.gstRate = BigDecimal.ZERO.setScale(2);
        }
        GstCalculator.LineTax tax = GstCalculator.calculateLine(quantity, unitPrice, gstRate, sameState);
        this.amount = tax.amount();
        this.cgstAmount = tax.cgst();
        this.sgstAmount = tax.sgst();
        this.igstAmount = tax.igst();
    }

    public Long getId() {
        return id;
    }

    public short getLineNumber() {
        return lineNumber;
    }

    public Item getItem() {
        return item;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getHsnSacCode() {
        return hsnSacCode;
    }

    public String getUnit() {
        return unit;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getGstRate() {
        return gstRate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getCgstAmount() {
        return cgstAmount;
    }

    public BigDecimal getSgstAmount() {
        return sgstAmount;
    }

    public BigDecimal getIgstAmount() {
        return igstAmount;
    }
}
