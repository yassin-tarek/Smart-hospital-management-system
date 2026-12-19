package com.careflow.state;

import com.careflow.model.enums.AppointmentStatus;

import java.util.Set;

/** Final status: the appointment was cancelled. */
public class CancelledState implements AppointmentState {

    private static final Set<AppointmentStatus> NEXT = Set.of();

    @Override
    public AppointmentStatus status() {
        return AppointmentStatus.CANCELLED;
    }

    @Override
    public boolean canMoveTo(AppointmentStatus next) {
        return NEXT.contains(next);
    }

    @Override
    public boolean canReschedule() {
        return false;
    }
}
