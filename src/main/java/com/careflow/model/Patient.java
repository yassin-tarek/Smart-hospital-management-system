
package com.careflow.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;

public class Patient extends Person {

    // Attributes
    private final String address;
    private final LocalDate dateOfBirth;
    private final String emergencyName;
    private final String emergencyPhone;
    private final String allergies;
    private final boolean active;
    private final LocalDateTime createdAt;


    // Constructor for registering a new patient
      public Patient(
          String fullName,
          String phone,
          String address,
          LocalDate dateOfBirth,
          String emergencyName,
          String emergencyPhone,
          String allergies) {
          
      super(0, fullName, phone);
      validateDateOfBirth(dateOfBirth);
        
        this.address = address;
        this.dateOfBirth = dateOfBirth;
        this.emergencyName = emergencyName;
        this.emergencyPhone = emergencyPhone;
        this.allergies = allergies;
        this.active = true;
        this.createdAt = null; // Set by the database
    }


    // Constructor for retrieving an existing patient from the database
    public Patient(
        int id,
        String fullName,
        String phone,
        String address,
        LocalDate dateOfBirth,
        String emergencyName,
        String emergencyPhone,
        String allergies,
        boolean active,
        LocalDateTime createdAt) {

    super(id, fullName, phone);

    validateDateOfBirth(dateOfBirth);

    if (createdAt == null) {
        throw new IllegalArgumentException("Creation date is required.");
    }

    this.address = address;
    this.dateOfBirth = dateOfBirth;
    this.emergencyName = emergencyName;
    this.emergencyPhone = emergencyPhone;
    this.allergies = allergies;
    this.active = active;
    this.createdAt = createdAt;
}


    // Common validation
    

    private static void validateDateOfBirth(LocalDate dateOfBirth) {

    if (dateOfBirth == null) {
        throw new IllegalArgumentException(
                "Date of birth is required."
        );
    }

    if (dateOfBirth.isAfter(LocalDate.now())) {
        throw new IllegalArgumentException(
                "Date of birth cannot be in the future."
        );
    }
}

    // Generate patient code
    public String getCode() {

        if (getId() <= 0) {
            throw new IllegalStateException(
                    "Patient must be saved before generating a code.");
        }

        return String.format("PAT-%05d", getId());
    }


    // Calculate patient age
    public int getAge() {

        if (dateOfBirth == null) {
            return 0;
        }

        return Period.between(
                dateOfBirth,
                LocalDate.now()
        ).getYears();
    }


    // Getters

 
    public String getAddress() {
        return address;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public String getEmergencyName() {
        return emergencyName;
    }

    public String getEmergencyPhone() {
        return emergencyPhone;
    }

    public String getAllergies() {
        return allergies;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
