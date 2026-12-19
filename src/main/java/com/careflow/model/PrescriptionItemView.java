package com.careflow.model;

/** Detail row for a prescription item including live stock and already-dispensed count. */
public record PrescriptionItemView(
        int itemId,
        int prescriptionId,
        int medicationId,
        String medicationName,
        String dosage,
        String frequency,
        int durationDays,
        String instructions,
        int prescribedQty,
        int dispensedQty,
        int stockQty,
        long unitPrice
) {
    public int remainingToDispense() {
        return Math.max(0, prescribedQty - dispensedQty);
    }
}
