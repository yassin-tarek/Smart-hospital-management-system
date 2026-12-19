package com.careflow.model;

import com.careflow.model.enums.InvoiceStatus;

/** Summary row displayed in the billing invoice list. */
public record InvoiceSummaryView(
        int invoiceId,
        String invoiceNumber,
        int patientId,
        String patientName,
        Integer appointmentId,
        long subtotal,
        long discount,
        long total,
        long paid,
        long remaining,
        InvoiceStatus status,
        String createdAt
) {
}
