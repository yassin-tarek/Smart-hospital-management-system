package com.careflow.state;

import com.careflow.model.enums.AppointmentStatus;

/**
 * The rules of one appointment status (State pattern).
 * Services ask the state what is allowed instead of using if/else on the enum.
 */
public interface AppointmentState {

    /** The status this object stands for. */
    AppointmentStatus status();

    /** True when an appointment in this status may change to the next one. */
    boolean canMoveTo(AppointmentStatus next);

    /** True when an appointment in this status may be given a new time. */
    boolean canReschedule();
}
