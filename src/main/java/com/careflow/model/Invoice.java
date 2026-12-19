package com.careflow.model;

import com.careflow.model.enums.InvoiceStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Patient invoice. Derived figures (number, subtotal, total, paid, remaining, status)
 * are computed rather than stored to preserve 3NF.
 */
public class Invoice {

    private int id;
    private int patientId;
    private Integer appointmentId;
    private long discount;
    private int createdBy;
    private LocalDateTime createdAt;
    private List<InvoiceItem> items = new ArrayList<>();
    private List<Payment> payments = new ArrayList<>();

    public Invoice() {
    }

    public Invoice(int id, int patientId, Integer appointmentId, long discount,
                   int createdBy, LocalDateTime createdAt,
                   List<InvoiceItem> items, List<Payment> payments) {
        this.id = id;
        this.patientId = patientId;
        this.appointmentId = appointmentId;
        this.discount = discount;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.items = items == null ? new ArrayList<>() : new ArrayList<>(items);
        this.payments = payments == null ? new ArrayList<>() : new ArrayList<>(payments);
    }

    public String getNumber() {
        int year = createdAt != null ? createdAt.getYear() : LocalDateTime.now().getYear();
        return String.format("INV-%d-%04d", year, id);
    }

    public long getSubtotal() {
        long sum = 0;
        for (InvoiceItem item : items) {
            sum += item.getAmount();
        }
        return sum;
    }

    public long getTotal() {
        return getSubtotal() - discount;
    }

    public long getPaid() {
        long sum = 0;
        for (Payment payment : payments) {
            sum += payment.getAmount();
        }
        return sum;
    }

    public long getRemaining() {
        return getTotal() - getPaid();
    }

    public InvoiceStatus getStatus() {
        long remaining = getRemaining();
        if (remaining <= 0) {
            return InvoiceStatus.PAID;
        }
        if (getPaid() == 0) {
            return InvoiceStatus.UNPAID;
        }
        return InvoiceStatus.PARTIALLY_PAID;
    }

    public void addItem(InvoiceItem item) {
        if (item != null) {
            items.add(item);
        }
    }

    public void addPayment(Payment payment) {
        if (payment != null) {
            payments.add(payment);
        }
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getPatientId() {
        return patientId;
    }

    public void setPatientId(int patientId) {
        this.patientId = patientId;
    }

    public Integer getAppointmentId() {
        return appointmentId;
    }

    public void setAppointmentId(Integer appointmentId) {
        this.appointmentId = appointmentId;
    }

    public long getDiscount() {
        return discount;
    }

    public void setDiscount(long discount) {
        this.discount = discount;
    }

    public int getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(int createdBy) {
        this.createdBy = createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<InvoiceItem> getItems() {
        return items;
    }

    public void setItems(List<InvoiceItem> items) {
        this.items = items == null ? new ArrayList<>() : new ArrayList<>(items);
    }

    public List<Payment> getPayments() {
        return payments;
    }

    public void setPayments(List<Payment> payments) {
        this.payments = payments == null ? new ArrayList<>() : new ArrayList<>(payments);
    }
}
