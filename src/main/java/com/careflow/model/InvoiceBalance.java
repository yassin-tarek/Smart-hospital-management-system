package com.careflow.model;

import com.careflow.model.enums.InvoiceStatus;

/** Read-only projection matching the SQLite invoice_balance view. */
public record InvoiceBalance(
        int invoiceId,
        int patientId,
        long subtotal,
        long discount,
        long total,
        long paid,
        long remaining,
        InvoiceStatus status
) {
}
