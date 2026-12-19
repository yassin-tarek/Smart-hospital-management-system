package com.careflow.model;

import com.careflow.model.enums.PaymentMethod;

import java.time.LocalDateTime;

/** One payment recorded against an invoice. requestToken prevents duplicate double-clicks. */
public class Payment {

    private int id;
    private int invoiceId;
    private long amount;
    private PaymentMethod method;
    private String requestToken;
    private int receivedBy;
    private LocalDateTime paidAt;

    public Payment() {
    }

    public Payment(int id, int invoiceId, long amount, PaymentMethod method,
                   String requestToken, int receivedBy, LocalDateTime paidAt) {
        this.id = id;
        this.invoiceId = invoiceId;
        this.amount = amount;
        this.method = method;
        this.requestToken = requestToken;
        this.receivedBy = receivedBy;
        this.paidAt = paidAt;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getInvoiceId() {
        return invoiceId;
    }

    public void setInvoiceId(int invoiceId) {
        this.invoiceId = invoiceId;
    }

    public long getAmount() {
        return amount;
    }

    public void setAmount(long amount) {
        this.amount = amount;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public void setMethod(PaymentMethod method) {
        this.method = method;
    }

    public String getRequestToken() {
        return requestToken;
    }

    public void setRequestToken(String requestToken) {
        this.requestToken = requestToken;
    }

    public int getReceivedBy() {
        return receivedBy;
    }

    public void setReceivedBy(int receivedBy) {
        this.receivedBy = receivedBy;
    }

    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(LocalDateTime paidAt) {
        this.paidAt = paidAt;
    }
}
