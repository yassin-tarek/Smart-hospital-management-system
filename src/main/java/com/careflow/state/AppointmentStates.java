package com.careflow.state;

import com.careflow.exception.BusinessRuleException;
import com.careflow.model.enums.AppointmentStatus;

import java.util.EnumMap;
import java.util.Map;

/** Finds the state object for a status. The state objects hold no data, so they are shared. */
public final class AppointmentStates {

    private static final Map<AppointmentStatus, AppointmentState> STATES =
            new EnumMap<>(AppointmentStatus.class);

    static {
        register(new BookedState());
        register(new CheckedInState());
        register(new InProgressState());
        register(new CompletedState());
        register(new CancelledState());
        register(new NoShowState());
    }

    private AppointmentStates() {
        // Prevent creating objects from this class.
    }

    public static AppointmentState of(AppointmentStatus status) {

        AppointmentState state = status == null ? null : STATES.get(status);

        if (state == null) {
            throw new IllegalArgumentException("Unknown status: " + status);
        }
        return state;
    }

    /** Throws a message ready to show to the user when the change is not allowed. */
    public static void requireMove(
            AppointmentStatus from, AppointmentStatus to) {

        if (!of(from).canMoveTo(to)) {
            throw new BusinessRuleException(
                    "An appointment that is " + label(from)
                            + " cannot become " + label(to) + ".");
        }
    }

    /** Throws when the appointment may not be given a new time. */
    public static void requireCanReschedule(AppointmentStatus status) {

        if (!of(status).canReschedule()) {
            throw new BusinessRuleException(
                    "Only booked appointments can be rescheduled. "
                            + "This one is " + label(status) + ".");
        }
    }

    private static void register(AppointmentState state) {
        STATES.put(state.status(), state);
    }

    private static String label(AppointmentStatus status) {
        return status.name().toLowerCase().replace('_', ' ');
    }
}
