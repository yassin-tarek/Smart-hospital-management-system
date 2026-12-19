
package com.careflow.model;

public class Doctor extends Person {

    // Attributes
    private final int userId;
    private final int departmentId;
    private final String specialty;
    private final long consultationFee;
    private final int slotMinutes;
    private final boolean active;


    // Constructor for registering a new doctor
    public Doctor(
            int userId,
            String fullName,
            String phone,
            int departmentId,
            String specialty,
            long consultationFee,
            int slotMinutes) {

        super(0, fullName, phone);

        validateUserId(userId);
        validateDepartmentId(departmentId);
        validateSpecialty(specialty);
        validateConsultationFee(consultationFee);
        validateSlotMinutes(slotMinutes);

        this.userId = userId;
        this.departmentId = departmentId;
        this.specialty = specialty.trim();
        this.consultationFee = consultationFee;
        this.slotMinutes = slotMinutes;
        this.active = true;
    }


    // Constructor for retrieving an existing doctor
    public Doctor(
            int id,
            int userId,
            String fullName,
            String phone,
            int departmentId,
            String specialty,
            long consultationFee,
            int slotMinutes,
            boolean active) {

        super(id, fullName, phone);
        validateId(id);
        validateUserId(userId);
        validateDepartmentId(departmentId);
        validateSpecialty(specialty);
        validateConsultationFee(consultationFee);
        validateSlotMinutes(slotMinutes);

        this.userId = userId;
        this.departmentId = departmentId;
        this.specialty = specialty.trim();
        this.consultationFee = consultationFee;
        this.slotMinutes = slotMinutes;
        this.active = active;
    }


    // Validation methods

    private static void validateUserId(int userId) {
        if (userId <= 0) {
            throw new IllegalArgumentException(
                    "User ID must be positive.");
        }
    }

    private static void validateDepartmentId(int departmentId) {
        if (departmentId <= 0) {
            throw new IllegalArgumentException(
                    "Department ID must be positive.");
        }
    }

    private static void validateSpecialty(String specialty) {
        if (specialty == null || specialty.isBlank()) {
            throw new IllegalArgumentException(
                    "Specialty cannot be empty.");
        }
    }

    private static void validateConsultationFee(long fee) {
        if (fee < 0) {
            throw new IllegalArgumentException(
                    "Consultation fee cannot be negative.");
        }
    }

    private static void validateSlotMinutes(int slotMinutes) {
        if (slotMinutes < 5 || slotMinutes > 120) {
            throw new IllegalArgumentException(
                    "Slot duration must be between 5 and 120 minutes.");
        }
    }

    private static void validateId(int id) {
    if (id <= 0) {
        throw new IllegalArgumentException(
                "Doctor ID must be positive.");
    }
    }

    // Override display name
    @Override
    public String getDisplayName() {
        return "Dr. " + super.getDisplayName();
    }


    // Getters

    public int getUserId() {
        return userId;
    }

    public int getDepartmentId() {
        return departmentId;
    }

    public String getSpecialty() {
        return specialty;
    }

    public long getConsultationFee() {
        return consultationFee;
    }

    public int getSlotMinutes() {
        return slotMinutes;
    }

    public boolean isActive() {
        return active;
    }
}
