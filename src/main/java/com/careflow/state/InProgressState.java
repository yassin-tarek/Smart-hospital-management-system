package com.careflow.state;

import com.careflow.model.enums.AppointmentStatus;

import java.util.Set;

/** The doctor is seeing the patient. */
public class InProgressState implements AppointmentState {

    private static final Set<AppointmentStatus> NEXT = Set.of(AppointmentStatus.COMPLETED);

    @Override
    public AppointmentStatus status() {
        return AppointmentStatus.IN_PROGRESS;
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
