
package com.careflow.model;

public class Department {

    private final int id;
    private final String name;
    private final String description;
    private final boolean active;

    // Constructor for creating a new department
    public Department(String name, String description) {

        this(0, name, description, true);
    }

    // Constructor for retrieving an existing department
    public Department(
            int id,
            String name,
            String description,
            boolean active) {

        validateId(id);
        validateName(name);

        this.id = id;
        this.name = name.trim();
        this.description = description == null
                ? null
                : description.trim();
        this.active = active;
    }

    // Validate department ID
    private static void validateId(int id) {

        if (id < 0) {
            throw new IllegalArgumentException(
                    "Department ID cannot be negative."
            );
        }
    }

    // Validate department name
    private static void validateName(String name) {

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "Department name is required."
            );
        }
    }


    @Override
    public String toString() {
    return "Department{" +
            "id=" + id +
            ", name='" + name + '\'' +
            ", description='" + description + '\'' +
            ", active=" + active +
            '}';
    }

    // Getters
    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public boolean isActive() {
        return active;
    }
}
