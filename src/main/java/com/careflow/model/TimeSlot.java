package com.careflow.model;

import java.time.LocalDateTime;

/**
 * A bookable period of one doctor's day. It is calculated, never stored:
 * the schedule says when the doctor works, the appointments say what is taken.
 */
public class TimeSlot {

    private final LocalDateTime start;
    private final LocalDateTime end;
    private final boolean occupied;

    public TimeSlot(LocalDateTime start, LocalDateTime end, boolean occupied) {

        if (start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException(
                    "A slot needs a start and a later end.");
        }

        this.start = start;
        this.end = end;
        this.occupied = occupied;
    }

    public LocalDateTime getStart() {
        return start;
    }

    public LocalDateTime getEnd() {
        return end;
    }

    public boolean isOccupied() {
        return occupied;
    }

    /** True when the two slots share any time. Touching slots do not overlap. */
    public boolean overlaps(TimeSlot other) {
        return start.isBefore(other.end) && other.start.isBefore(end);
    }

    @Override
    public String toString() {
        return start + " - " + end + (occupied ? " (taken)" : " (free)");
    }
}
