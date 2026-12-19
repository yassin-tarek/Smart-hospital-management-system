package com.careflow.state;

import com.careflow.model.enums.AppointmentStatus;

import java.util.Set;

/** The patient arrived and is in the queue. */
public class CheckedInState implements AppointmentState {

    private static final Set<AppointmentStatus> NEXT = Set.of(
            AppointmentStatus.IN_PROGRESS,
            AppointmentStatus.NO_SHOW);

    @Override
    public AppointmentStatus status() {
        return AppointmentStatus.CHECKED_IN;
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
