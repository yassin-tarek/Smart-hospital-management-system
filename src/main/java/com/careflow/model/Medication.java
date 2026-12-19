package com.careflow.model;

/** Pharmacy inventory item. Prices are stored as integer piasters (1 EGP = 100). */
public class Medication {

    private int id;
    private String name;
    private String category;
    private int stockQty;
    private int reorderLevel;
    private long unitPrice;
    private boolean active;

    public Medication() {
        this.active = true;
    }

    public Medication(int id, String name, String category, int stockQty,
                      int reorderLevel, long unitPrice, boolean active) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.stockQty = stockQty;
        this.reorderLevel = reorderLevel;
        this.unitPrice = unitPrice;
        this.active = active;
    }

    public boolean isLowStock() {
        return stockQty <= reorderLevel;
    }

    public boolean isOutOfStock() {
        return stockQty <= 0;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public int getStockQty() {
        return stockQty;
    }

    public void setStockQty(int stockQty) {
        this.stockQty = stockQty;
    }

    public int getReorderLevel() {
        return reorderLevel;
    }

    public void setReorderLevel(int reorderLevel) {
        this.reorderLevel = reorderLevel;
    }

    public long getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(long unitPrice) {
        this.unitPrice = unitPrice;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    @Override
    public String toString() {
        return name + " (stock: " + stockQty + ")";
    }
}
