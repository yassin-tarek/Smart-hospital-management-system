package com.careflow.app;

import com.careflow.dao.PermissionDao;
import com.careflow.dao.UserDao;
import com.careflow.exception.DataAccessException;
import com.careflow.model.User;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;
import com.careflow.util.PasswordHasher;

import java.sql.SQLException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Makes sure the demo accounts and the role permissions exist.
 *
 * Why Java and not seed.sql? A password hash needs PBKDF2 and a random
 * salt, which SQL cannot do. This class runs after DatabaseInitializer
 * and is safe to run on every start.
 *
 * The passwords are for demonstration only (username + "123").
 */
public final class DemoDataSeeder {

    /** Which permissions each role holds. */
    public static final Map<Role, Set<Permission>> DEFAULT_PERMISSIONS;

    static {
        Map<Role, Set<Permission>> map = new EnumMap<>(Role.class);
        map.put(Role.ADMIN, EnumSet.of(
                Permission.ADMIN_MANAGE, Permission.REPORT_VIEW));
        map.put(Role.RECEPTIONIST, EnumSet.of(
                Permission.PATIENT_MANAGE, Permission.APPOINTMENT_MANAGE,
                Permission.QUEUE_MANAGE));
        map.put(Role.DOCTOR, EnumSet.of(
                Permission.CONSULTATION_MANAGE, Permission.QUEUE_CALL));
        map.put(Role.PHARMACIST, EnumSet.of(
                Permission.PHARMACY_MANAGE));
        map.put(Role.ACCOUNTANT, EnumSet.of(
                Permission.BILLING_MANAGE, Permission.REPORT_VIEW));
        DEFAULT_PERMISSIONS = Collections.unmodifiableMap(map);
    }

    private record DemoUser(String username, String fullName, Role role) { }

    private static final DemoUser[] DEMO_USERS = {
            new DemoUser("admin", "Admin User", Role.ADMIN),
            new DemoUser("recep", "Hana Adel", Role.RECEPTIONIST),
            new DemoUser("ahmed", "Dr. Ahmed", Role.DOCTOR),
            new DemoUser("sara", "Dr. Sara", Role.DOCTOR),
            new DemoUser("pharma", "Omar Fathy", Role.PHARMACIST),
            new DemoUser("account", "Mai Samy", Role.ACCOUNTANT)
    };

    // The sample data in the design uses this fake salt for its users.
    private static final String PLACEHOLDER_SALT = "S";

    private DemoDataSeeder() {
        // Prevent creating objects from this class.
    }

    public static void seed() {

        UserDao userDao = new UserDao();
        PermissionDao permissionDao = new PermissionDao();

        try {
            for (Map.Entry<Role, Set<Permission>> entry
                    : DEFAULT_PERMISSIONS.entrySet()) {
                for (Permission permission : entry.getValue()) {
                    permissionDao.grant(entry.getKey(), permission);
                }
            }

            for (DemoUser demo : DEMO_USERS) {
                Optional<User> existing =
                        userDao.findByUsername(demo.username());

                if (existing.isEmpty()) {
                    createUser(userDao, demo);

                } else if (PLACEHOLDER_SALT.equals(
                        existing.get().getSalt())) {
                    // The account came from sample data with a fake
                    // password. Give it a real one.
                    String salt = PasswordHasher.newSalt();
                    String hash = PasswordHasher.hash(passwordOf(demo), salt);
                    userDao.updatePassword(existing.get().getId(), hash, salt);
                }
            }

        } catch (SQLException e) {
            throw new DataAccessException(
                    "The demo accounts could not be created.", e);
        }
    }

    private static void createUser(UserDao userDao, DemoUser demo)
            throws SQLException {

        String salt = PasswordHasher.newSalt();
        String hash = PasswordHasher.hash(passwordOf(demo), salt);

        userDao.insert(
                demo.username(), hash, salt, demo.fullName(), demo.role());
    }

    private static String passwordOf(DemoUser demo) {
        return demo.username() + "123";
    }
}
