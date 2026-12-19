package com.careflow.model;

import com.careflow.model.enums.AppointmentStatus;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * One booked (or walk-in) visit of a patient to a doctor.
 * Times are kept to the minute, because the database compares them as text.
 */
public class Appointment {

    private final int id;
    private final int patientId;
    private final int doctorId;
    private final LocalDateTime startAt;
    private final LocalDateTime endAt;
    private final AppointmentStatus status;
    private final boolean walkIn;
    private final String reason;
    private final int createdBy;

    // Constructor for a new appointment (always starts as BOOKED)
    public Appointment(
            int patientId,
            int doctorId,
            LocalDateTime startAt,
            LocalDateTime endAt,
            boolean walkIn,
            String reason,
            int createdBy) {

        this(0, patientId, doctorId, startAt, endAt,
                AppointmentStatus.BOOKED, walkIn, reason, createdBy);
    }

    // Constructor for retrieving an existing appointment
    public Appointment(
            int id,
            int patientId,
            int doctorId,
            LocalDateTime startAt,
            LocalDateTime endAt,
            AppointmentStatus status,
            boolean walkIn,
            String reason,
            int createdBy) {

        if (patientId <= 0) {
            throw new IllegalArgumentException("Patient ID must be positive.");
        }
        if (doctorId <= 0) {
            throw new IllegalArgumentException("Doctor ID must be positive.");
        }
        if (createdBy <= 0) {
            throw new IllegalArgumentException("Creator ID must be positive.");
        }
        if (startAt == null || endAt == null) {
            throw new IllegalArgumentException(
                    "Start and end time are required.");
        }
        if (!endAt.isAfter(startAt)) {
            throw new IllegalArgumentException(
                    "End time must be after start time.");
        }
        if (status == null) {
            throw new IllegalArgumentException("Status is required.");
        }

        this.id = id;
        this.patientId = patientId;
        this.doctorId = doctorId;
        this.startAt = startAt.truncatedTo(ChronoUnit.MINUTES);
        this.endAt = endAt.truncatedTo(ChronoUnit.MINUTES);
        this.status = status;
        this.walkIn = walkIn;
        this.reason = (reason == null || reason.isBlank())
                ? null : reason.trim();
        this.createdBy = createdBy;
    }

    public int getId() {
        return id;
    }

    public int getPatientId() {
        return patientId;
    }

    public int getDoctorId() {
        return doctorId;
    }

    public LocalDateTime getStartAt() {
        return startAt;
    }

    public LocalDateTime getEndAt() {
        return endAt;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public boolean isWalkIn() {
        return walkIn;
    }

    public String getReason() {
        return reason;
    }

    public int getCreatedBy() {
        return createdBy;
    }
}
