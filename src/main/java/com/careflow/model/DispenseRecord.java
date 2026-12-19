package com.careflow.model;

import java.time.LocalDateTime;

/** Records a full or partial dispensing event for a single prescription item. */
public class DispenseRecord {

    private int id;
    private int prescriptionItemId;
    private int pharmacistId;
    private int quantity;
    private LocalDateTime dispensedAt;

    public DispenseRecord() {
    }

    public DispenseRecord(int id, int prescriptionItemId, int pharmacistId,
                          int quantity, LocalDateTime dispensedAt) {
        this.id = id;
        this.prescriptionItemId = prescriptionItemId;
        this.pharmacistId = pharmacistId;
        this.quantity = quantity;
        this.dispensedAt = dispensedAt;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getPrescriptionItemId() {
        return prescriptionItemId;
    }

    public void setPrescriptionItemId(int prescriptionItemId) {
        this.prescriptionItemId = prescriptionItemId;
    }

    public int getPharmacistId() {
        return pharmacistId;
    }

    public void setPharmacistId(int pharmacistId) {
        this.pharmacistId = pharmacistId;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public LocalDateTime getDispensedAt() {
        return dispensedAt;
    }

    public void setDispensedAt(LocalDateTime dispensedAt) {
        this.dispensedAt = dispensedAt;
    }
}
