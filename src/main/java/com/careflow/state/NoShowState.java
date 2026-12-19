package com.careflow.state;

import com.careflow.model.enums.AppointmentStatus;

import java.util.Set;

/** Final status: the patient never came. */
public class NoShowState implements AppointmentState {

    private static final Set<AppointmentStatus> NEXT = Set.of();

    @Override
    public AppointmentStatus status() {
        return AppointmentStatus.NO_SHOW;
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
