package com.careflow.state;

import com.careflow.model.enums.AppointmentStatus;

import java.util.Set;

/** Final status: the visit is finished. */
public class CompletedState implements AppointmentState {

    private static final Set<AppointmentStatus> NEXT = Set.of();

    @Override
    public AppointmentStatus status() {
        return AppointmentStatus.COMPLETED;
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
