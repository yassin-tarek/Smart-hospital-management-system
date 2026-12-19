package com.careflow.model;

import com.careflow.model.enums.PrescriptionStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Doctor's medication order attached to a consultation (at most one per consultation). */
public class Prescription {

    private int id;
    private int consultationId;
    private PrescriptionStatus status;
    private String rejectionReason;
    private LocalDateTime createdAt;
    private List<PrescriptionItem> items = new ArrayList<>();

    public Prescription() {
        this.status = PrescriptionStatus.PENDING;
    }

    public Prescription(int id, int consultationId, PrescriptionStatus status,
                        String rejectionReason, LocalDateTime createdAt,
                        List<PrescriptionItem> items) {
        this.id = id;
        this.consultationId = consultationId;
        this.status = status == null ? PrescriptionStatus.PENDING : status;
        this.rejectionReason = rejectionReason;
        this.createdAt = createdAt;
        this.items = items == null ? new ArrayList<>() : new ArrayList<>(items);
    }

    public void addItem(PrescriptionItem item) {
        if (item != null) {
            items.add(item);
        }
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getConsultationId() {
        return consultationId;
    }

    public void setConsultationId(int consultationId) {
        this.consultationId = consultationId;
    }

    public PrescriptionStatus getStatus() {
        return status;
    }

    public void setStatus(PrescriptionStatus status) {
        this.status = status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<PrescriptionItem> getItems() {
        return items;
    }

    public void setItems(List<PrescriptionItem> items) {
        this.items = items == null ? new ArrayList<>() : new ArrayList<>(items);
    }
}
