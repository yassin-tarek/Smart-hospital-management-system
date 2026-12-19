package com.careflow.model;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * One working period of a doctor, for example Wednesday 09:00 to 15:00.
 * It repeats every week. Stored in the doctor_schedule table.
 */
public class DoctorSchedule {

    private final int id;
    private final int doctorId;
    private final DayOfWeek dayOfWeek;
    private final LocalTime startTime;
    private final LocalTime endTime;

    // Constructor for a period that is not saved yet
    public DoctorSchedule(
            int doctorId,
            DayOfWeek dayOfWeek,
            LocalTime startTime,
            LocalTime endTime) {

        this(0, doctorId, dayOfWeek, startTime, endTime);
    }

    // Constructor for retrieving an existing period
    public DoctorSchedule(
            int id,
            int doctorId,
            DayOfWeek dayOfWeek,
            LocalTime startTime,
            LocalTime endTime) {

        if (doctorId <= 0) {
            throw new IllegalArgumentException(
                    "Doctor ID must be positive.");
        }
        if (dayOfWeek == null) {
            throw new IllegalArgumentException(
                    "Day of week is required.");
        }
        if (startTime == null || endTime == null) {
            throw new IllegalArgumentException(
                    "Start and end time are required.");
        }
        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException(
                    "End time must be after start time.");
        }

        this.id = id;
        this.doctorId = doctorId;
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public int getId() {
        return id;
    }

    public int getDoctorId() {
        return doctorId;
    }

    public DayOfWeek getDayOfWeek() {
        return dayOfWeek;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    /**
     * True when the whole visit from start to end lies inside this period.
     * A visit that ends exactly when the period ends is allowed.
     */
    public boolean covers(LocalDateTime start, LocalDateTime end) {

        if (start == null || end == null || !end.isAfter(start)) {
            return false;
        }
        if (!start.toLocalDate().equals(end.toLocalDate())) {
            return false;
        }

        return start.getDayOfWeek() == dayOfWeek
                && !start.toLocalTime().isBefore(startTime)
                && !end.toLocalTime().isAfter(endTime);
    }

    /** True when this period and the other one share any time on the same day. */
    public boolean overlaps(DoctorSchedule other) {

        return dayOfWeek == other.dayOfWeek
                && startTime.isBefore(other.endTime)
                && other.startTime.isBefore(endTime);
    }

    @Override
    public String toString() {
        return dayOfWeek + " " + startTime + "-" + endTime;
    }
}
