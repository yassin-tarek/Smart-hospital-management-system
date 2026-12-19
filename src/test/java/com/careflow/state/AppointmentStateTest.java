package com.careflow.state;

import com.careflow.Check;
import com.careflow.TestCase;
import com.careflow.exception.BusinessRuleException;
import com.careflow.model.TimeSlot;
import com.careflow.model.enums.AppointmentStatus;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.careflow.model.enums.AppointmentStatus.*;

/** Pure logic tests: no database needed. */
public class AppointmentStateTest implements TestCase {

    // The legal moves from the design. Everything else must be refused.
    private static final Map<AppointmentStatus, Set<AppointmentStatus>> ALLOWED =
            Map.of(
                    BOOKED, Set.of(CHECKED_IN, CANCELLED, NO_SHOW),
                    CHECKED_IN, Set.of(IN_PROGRESS, NO_SHOW),
                    IN_PROGRESS, Set.of(COMPLETED),
                    COMPLETED, Set.of(),
                    CANCELLED, Set.of(),
                    NO_SHOW, Set.of());

    @Override
    public String name() {
        return "AppointmentState";
    }

    @Override
    public void run() {
        everyTransitionMatchesTheDesign();
        onlyBookedCanBeRescheduled();
        everyStatusHasAState();
        requireMoveGivesReadableErrors();
        slotsOverlapOnlyWhenTheyShareTime();
    }

    private void everyTransitionMatchesTheDesign() {
        for (AppointmentStatus from : AppointmentStatus.values()) {
            for (AppointmentStatus to : AppointmentStatus.values()) {
                boolean expected = ALLOWED.get(from).contains(to);
                Check.equalTo(expected, AppointmentStates.of(from).canMoveTo(to),
                        from + " -> " + to);
            }
        }
    }

    private void onlyBookedCanBeRescheduled() {
        for (AppointmentStatus status : AppointmentStatus.values()) {
            Check.equalTo(status == BOOKED,
                    AppointmentStates.of(status).canReschedule(),
                    "canReschedule for " + status);
        }
    }

    private void everyStatusHasAState() {
        for (AppointmentStatus status : EnumSet.allOf(AppointmentStatus.class)) {
            Check.equalTo(status, AppointmentStates.of(status).status(),
                    "State object must report its own status");
        }
        Check.expectThrows(IllegalArgumentException.class,
                () -> AppointmentStates.of(null), "null status is invalid");
    }

    private void requireMoveGivesReadableErrors() {
        AppointmentStates.requireMove(BOOKED, CHECKED_IN); // allowed, no exception

        BusinessRuleException error = Check.expectThrows(
                BusinessRuleException.class,
                () -> AppointmentStates.requireMove(COMPLETED, CANCELLED),
                "A completed visit cannot be cancelled");
        Check.equalTo("An appointment that is completed cannot become cancelled.",
                error.getMessage(), "Message");

        Check.expectThrows(BusinessRuleException.class,
                () -> AppointmentStates.requireCanReschedule(CHECKED_IN),
                "A checked-in visit cannot be rescheduled");
    }

    private void slotsOverlapOnlyWhenTheyShareTime() {
        TimeSlot nine = slot(9, 0, 9, 30);

        Check.isFalse(nine.overlaps(slot(9, 30, 10, 0)),
                "Slots that only touch do not overlap");
        Check.isFalse(slot(9, 30, 10, 0).overlaps(nine), "Same, other direction");
        Check.isTrue(nine.overlaps(slot(9, 15, 9, 45)), "Partial overlap");
        Check.isTrue(nine.overlaps(slot(8, 0, 12, 0)), "Contained slot");
        Check.isTrue(nine.overlaps(nine), "A slot overlaps itself");

        Check.expectThrows(IllegalArgumentException.class,
                () -> slot(10, 0, 9, 0), "End before start is invalid");
    }

    private TimeSlot slot(int fromHour, int fromMin, int toHour, int toMin) {
        LocalDateTime day = LocalDateTime.of(2026, 12, 16, 0, 0);
        return new TimeSlot(day.withHour(fromHour).withMinute(fromMin),
                day.withHour(toHour).withMinute(toMin), false);
    }
}
