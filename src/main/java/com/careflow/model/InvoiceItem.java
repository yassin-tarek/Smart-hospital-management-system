package com.careflow.model;

import com.careflow.model.enums.ItemType;

/** One line item on an invoice. unitPrice is copied at the time of sale (3NF intentional copy). */
public class InvoiceItem {

    private int id;
    private int invoiceId;
    private ItemType type;
    private String description;
    private int quantity;
    private long unitPrice;
    private Integer dispenseId;

    public InvoiceItem() {
    }

    public InvoiceItem(int id, int invoiceId, ItemType type, String description,
                       int quantity, long unitPrice, Integer dispenseId) {
        this.id = id;
        this.invoiceId = invoiceId;
        this.type = type;
        this.description = description;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.dispenseId = dispenseId;
    }

    public long getAmount() {
        return quantity * unitPrice;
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

    public ItemType getType() {
        return type;
    }

    public void setType(ItemType type) {
        this.type = type;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public long getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(long unitPrice) {
        this.unitPrice = unitPrice;
    }

    public Integer getDispenseId() {
        return dispenseId;
    }

    public void setDispenseId(Integer dispenseId) {
        this.dispenseId = dispenseId;
    }
}
