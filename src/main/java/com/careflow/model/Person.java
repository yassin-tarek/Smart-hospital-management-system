package com.careflow.model;

public abstract class Person {

    private final int id;
    private final String fullName;
    private final String phone;

    // Constructor
    protected Person(int id, String fullName, String phone) {

        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Name is required.");
        }

        if (phone == null || phone.isBlank()) {
            throw new IllegalArgumentException("Phone is required.");
        }

        this.id = id;
        this.fullName = fullName.trim();
        this.phone = phone.trim();
    }

    // Display name
    public String getDisplayName() {
        return fullName;
    }

    // Getters
    public int getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }
}