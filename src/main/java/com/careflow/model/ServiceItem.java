package com.careflow.model;

import com.careflow.util.Money;

/** Billable hospital service (e.g., ECG, Blood test). Price is in piasters. */
public class ServiceItem {

    private int id;
    private String name;
    private long price;

    public ServiceItem() {
    }

    public ServiceItem(int id, String name, long price) {
        this.id = id;
        this.name = name;
        this.price = price;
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

    public long getPrice() {
        return price;
    }

    public void setPrice(long price) {
        this.price = price;
    }

    @Override
    public String toString() {
        return name + " (" + Money.format(price) + ")";
    }
}
