package com.careflow;

import com.careflow.app.DemoDataSeeder;
import com.careflow.exception.UnauthorizedException;
import com.careflow.model.User;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;
import com.careflow.service.AccessControl;
import com.careflow.service.Session;
import com.careflow.util.Screen;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.careflow.util.Screen.*;

/** Phase 2 goal: each role sees only its own screens. */
public class RoleNavigationTest implements TestCase {

    @Override
    public String name() {
        return "RoleNavigation";
    }

    @Override
    public void run() {

        Map<Role, Set<Screen>> expected = new EnumMap<>(Role.class);
        expected.put(Role.ADMIN, EnumSet.of(OVERVIEW, REPORTS, ADMINISTRATION));
        expected.put(Role.RECEPTIONIST,
                EnumSet.of(OVERVIEW, PATIENTS, APPOINTMENTS, QUEUE));
        expected.put(Role.DOCTOR, EnumSet.of(OVERVIEW, QUEUE, CONSULTATIONS));
        expected.put(Role.PHARMACIST, EnumSet.of(OVERVIEW, PHARMACY));
        expected.put(Role.ACCOUNTANT, EnumSet.of(OVERVIEW, BILLING, REPORTS));

        for (Role role : Role.values()) {
            Session session = new Session();
            AccessControl access = new AccessControl(session);
            session.start(userWith(role), DemoDataSeeder.DEFAULT_PERMISSIONS.get(role));

            Set<Screen> visible = EnumSet.noneOf(Screen.class);
            for (Screen screen : Screen.values()) {
                if (access.canAny(screen.getAnyOf())) {
                    visible.add(screen);
                }
            }

            Check.equalTo(expected.get(role), visible,
                    role + " must see only its own screens");
        }

        // Nobody logged in: nothing is visible.
        AccessControl loggedOut = new AccessControl(new Session());
        for (Screen screen : Screen.values()) {
            Check.isFalse(loggedOut.canAny(screen.getAnyOf()),
                    "A logged-out user must not see " + screen);
        }

        // An operation without the permission is refused.
        Session session = new Session();
        session.start(userWith(Role.PHARMACIST),
                DemoDataSeeder.DEFAULT_PERMISSIONS.get(Role.PHARMACIST));
        AccessControl access = new AccessControl(session);

        access.require(Permission.PHARMACY_MANAGE);   // allowed, no exception
        Check.expectThrows(UnauthorizedException.class,
                () -> access.require(Permission.BILLING_MANAGE),
                "A pharmacist must not pass a billing check");

        // After logout the permissions are gone.
        session.end();
        Check.isFalse(access.can(Permission.PHARMACY_MANAGE),
                "Permissions must be cleared at logout");
    }

    private static User userWith(Role role) {
        return new User(1, "test", "hash", "salt", "Test User",
                role, true, LocalDateTime.now());
    }
}
