package com.finbooks.invoice;

/** A rendered invoice PDF and the file name to save it under, e.g. "INV-000003.pdf". */
public record InvoicePdf(String fileName, byte[] content) {
}
