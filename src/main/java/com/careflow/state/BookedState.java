package com.careflow.state;

import com.careflow.model.enums.AppointmentStatus;

import java.util.Set;

/** Booked and waiting for the patient to arrive. The only status that can be moved. */
public class BookedState implements AppointmentState {

    private static final Set<AppointmentStatus> NEXT = Set.of(
            AppointmentStatus.CHECKED_IN,
            AppointmentStatus.CANCELLED,
            AppointmentStatus.NO_SHOW);

    @Override
    public AppointmentStatus status() {
        return AppointmentStatus.BOOKED;
    }

    @Override
    public boolean canMoveTo(AppointmentStatus next) {
        return NEXT.contains(next);
    }

    @Override
    public boolean canReschedule() {
        return true;
    }
}
