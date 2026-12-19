package com.careflow.model;

import com.careflow.model.enums.PrescriptionStatus;

/** Summary row displayed in the pharmacy pending-prescriptions table. */
public record PendingPrescriptionView(
        int prescriptionId,
        int consultationId,
        int appointmentId,
        String patientName,
        String doctorName,
        PrescriptionStatus status,
        String createdAt
) {
}
