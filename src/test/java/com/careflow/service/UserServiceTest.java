package com.careflow.service;

import com.careflow.Check;
import com.careflow.TestCase;
import com.careflow.dao.DoctorDao;
import com.careflow.dao.PermissionDao;
import com.careflow.dao.SettingDao;
import com.careflow.dao.UserDao;
import com.careflow.database.DatabaseConnection;
import com.careflow.database.DatabaseInitializer;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.UnauthorizedException;
import com.careflow.exception.ValidationException;
import com.careflow.model.User;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;
import com.careflow.util.PasswordHasher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.EnumSet;

/**
 * Accounts, role permissions and settings, including the protections that
 * stop an administrator from locking everyone out.
 * Uses a temporary database built from schema.sql and seed.sql
 * (user 1 = admin, user 2 = recep, users 3 and 4 = doctors with profiles).
 */
public class UserServiceTest implements TestCase {

    private final UserDao userDao = new UserDao();
    private final PermissionDao permissionDao = new PermissionDao();
    private final SettingDao settingDao = new SettingDao();
    private final DoctorDao doctorDao = new DoctorDao();

    @Override
    public String name() {
        return "UserService";
    }

    @Override
    public void run() throws Exception {

        Path file = Files.createTempFile("careflow-users-", ".db");
        String previous = System.getProperty(DatabaseConnection.URL_PROPERTY);
        System.setProperty(DatabaseConnection.URL_PROPERTY,
                "jdbc:sqlite:" + file.toAbsolutePath());

        try {
            DatabaseInitializer.initialize();

            UserService admin = serviceFor(1, "admin", Role.ADMIN,
                    EnumSet.of(Permission.ADMIN_MANAGE));

            onlyPeopleWithTheAdminPermissionMayUseIt();
            createRejectsBadInput(admin);
            User nurse = createStoresAHashedPassword(admin);
            resetPasswordReplacesTheOldOne(admin, nurse);
            updateRules(admin, nurse);
            activationRules(admin, nurse);
            lastAdministratorIsProtected(admin);
            permissionRules(admin);
            settingRules(admin);

        } finally {
            if (previous == null) {
                System.clearProperty(DatabaseConnection.URL_PROPERTY);
            } else {
                System.setProperty(DatabaseConnection.URL_PROPERTY, previous);
            }
            deleteQuietly(file);
            deleteQuietly(Path.of(file + "-wal"));
            deleteQuietly(Path.of(file + "-shm"));
        }
    }

    // ---------- tests ----------

    private void onlyPeopleWithTheAdminPermissionMayUseIt() {
        UserService receptionist = serviceFor(2, "recep", Role.RECEPTIONIST,
                EnumSet.of(Permission.PATIENT_MANAGE));

        Check.expectThrows(UnauthorizedException.class, receptionist::findAll,
                "A receptionist may not list accounts");
        Check.expectThrows(UnauthorizedException.class,
                () -> receptionist.create("someone", "secret1", "Some One", Role.DOCTOR),
                "A receptionist may not create accounts");
        Check.expectThrows(UnauthorizedException.class,
                () -> receptionist.saveMaxMissedCalls(5),
                "A receptionist may not change settings");
    }

    private void createRejectsBadInput(UserService admin) throws Exception {
        refused("Username must be", () -> admin.create("ab", "secret1", "Name", Role.DOCTOR));
        refused("Username must be", () -> admin.create("has space", "secret1", "Name", Role.DOCTOR));
        refused("Username must be", () -> admin.create("x".repeat(31), "secret1", "Name", Role.DOCTOR));
        refused("Username must be", () -> admin.create(null, "secret1", "Name", Role.DOCTOR));
        refused("at least 6", () -> admin.create("goodname", "12345", "Name", Role.DOCTOR));
        refused("at least 6", () -> admin.create("goodname", null, "Name", Role.DOCTOR));
        refused("Full name", () -> admin.create("goodname", "secret1", "  ", Role.DOCTOR));
        refused("Choose a role", () -> admin.create("goodname", "secret1", "Name", null));
        refused("already taken", () -> admin.create("ADMIN", "secret1", "Name", Role.DOCTOR));

        Check.equalTo(6, countUsers(admin), "Refused accounts must not be saved");
    }

    private User createStoresAHashedPassword(UserService admin) throws Exception {
        User nurse = admin.create(" nurse.one ", "secret1", " Nurse One ", Role.RECEPTIONIST);

        Check.equalTo("nurse.one", nurse.getUsername(), "Username is trimmed");
        Check.equalTo("Nurse One", nurse.getFullName(), "Name is trimmed");
        Check.equalTo(Role.RECEPTIONIST, nurse.getRole(), "Role");
        Check.isTrue(nurse.isActive(), "New accounts are active");
        Check.isFalse("secret1".equals(nurse.getPasswordHash()),
                "The password itself is never stored");
        Check.isTrue(PasswordHasher.matches("secret1", nurse.getSalt(), nurse.getPasswordHash()),
                "The stored hash matches the password");
        return nurse;
    }

    private void resetPasswordReplacesTheOldOne(UserService admin, User nurse)
            throws Exception {

        refused("at least 6", () -> admin.resetPassword(nurse.getId(), "short"));

        admin.resetPassword(nurse.getId(), "newsecret");
        User reloaded = userDao.findByUsername("nurse.one").orElseThrow();

        Check.isTrue(PasswordHasher.matches("newsecret", reloaded.getSalt(), reloaded.getPasswordHash()),
                "The new password works");
        Check.isFalse(PasswordHasher.matches("secret1", reloaded.getSalt(), reloaded.getPasswordHash()),
                "The old password no longer works");
    }

    private void updateRules(UserService admin, User nurse) throws Exception {
        admin.update(nurse.getId(), "Nurse Uno", Role.PHARMACIST);
        User reloaded = userDao.findByUsername("nurse.one").orElseThrow();
        Check.equalTo("Nurse Uno", reloaded.getFullName(), "Name changed");
        Check.equalTo(Role.PHARMACIST, reloaded.getRole(), "Role changed");

        refused("own role", () -> admin.update(1, "Admin User", Role.RECEPTIONIST));
        refused("doctor profile", () -> admin.update(3, "Dr. Ahmed", Role.RECEPTIONIST));
        refused("not found", () -> admin.update(9999, "Nobody", Role.DOCTOR));
        refused("Full name", () -> admin.update(nurse.getId(), "", Role.PHARMACIST));

        // Changing only the name of a doctor is fine.
        admin.update(3, "Dr. Ahmed Hassan", Role.DOCTOR);
        Check.equalTo("Dr. Ahmed Hassan", userDao.findByUsername("ahmed").orElseThrow().getFullName(),
                "A doctor's name can change");
    }

    private void activationRules(UserService admin, User nurse) throws Exception {
        admin.setActive(nurse.getId(), false);
        Check.isFalse(userDao.findByUsername("nurse.one").orElseThrow().isActive(), "Deactivated");

        admin.setActive(nurse.getId(), true);
        Check.isTrue(userDao.findByUsername("nurse.one").orElseThrow().isActive(), "Reactivated");

        refused("own account", () -> admin.setActive(1, false));
        refused("not found", () -> admin.setActive(9999, false));
    }

    // Someone with ADMIN_MANAGE who is not the administrator account tries to
    // switch off the only administrator.
    private void lastAdministratorIsProtected(UserService admin) throws Exception {
        UserService other = serviceFor(2, "recep", Role.RECEPTIONIST,
                EnumSet.of(Permission.ADMIN_MANAGE));

        refused("administrator", () -> other.setActive(1, false));
        refused("administrator", () -> other.update(1, "Admin User", Role.DOCTOR));

        User second = admin.create("admin.two", "secret1", "Second Admin", Role.ADMIN);

        other.setActive(1, false);   // allowed now: another admin is active
        Check.isFalse(userDao.findByUsername("admin").orElseThrow().isActive(),
                "The first administrator can be switched off when another exists");

        refused("administrator", () -> other.setActive(second.getId(), false));

        other.setActive(1, true);    // leave the system as we found it
    }

    private void permissionRules(UserService admin) throws Exception {
        Check.isTrue(admin.getPermissions(Role.RECEPTIONIST).contains(Permission.PATIENT_MANAGE),
                "Seeded receptionist permission is visible");

        refused("Administration permission",
                () -> admin.setPermissions(Role.ADMIN, EnumSet.of(Permission.REPORT_VIEW)));
        Check.expectThrows(ValidationException.class,
                () -> admin.setPermissions(Role.ACCOUNTANT, null),
                "Null permission set is invalid");

        admin.setPermissions(Role.ACCOUNTANT, EnumSet.of(Permission.REPORT_VIEW));
        Check.equalTo(EnumSet.of(Permission.REPORT_VIEW), admin.getPermissions(Role.ACCOUNTANT),
                "Permissions are replaced, not added to");

        admin.setPermissions(Role.ACCOUNTANT,
                EnumSet.of(Permission.BILLING_MANAGE, Permission.REPORT_VIEW));
        Check.equalTo(2, admin.getPermissions(Role.ACCOUNTANT).size(), "Restored");

        admin.setPermissions(Role.ACCOUNTANT, EnumSet.noneOf(Permission.class));
        Check.equalTo(0, admin.getPermissions(Role.ACCOUNTANT).size(),
                "A role may have no permissions");
        admin.setPermissions(Role.ACCOUNTANT,
                EnumSet.of(Permission.BILLING_MANAGE, Permission.REPORT_VIEW));
    }

    private void settingRules(UserService admin) throws Exception {
        Check.equalTo(3, admin.getMaxMissedCalls(), "Seed default");

        admin.saveMaxMissedCalls(5);
        Check.equalTo(5, admin.getMaxMissedCalls(), "Saved");

        refused("between 1 and 10", () -> admin.saveMaxMissedCalls(0));
        refused("between 1 and 10", () -> admin.saveMaxMissedCalls(11));
        Check.equalTo(5, admin.getMaxMissedCalls(), "A refused value changes nothing");

        admin.saveMaxMissedCalls(1);    // lower boundary
        admin.saveMaxMissedCalls(10);   // upper boundary
        Check.equalTo(10, admin.getMaxMissedCalls(), "Upper boundary accepted");

        // A stored value that is not a number falls back to the default.
        settingDao.put("max_missed_calls", "banana");
        Check.equalTo(3, admin.getMaxMissedCalls(), "Broken value falls back to 3");
        settingDao.put("max_missed_calls", "3");
    }

    // ---------- helpers ----------

    private void refused(String expectedPart, Check.Action action) {
        com.careflow.exception.HospitalException error = Check.expectThrows(
                com.careflow.exception.HospitalException.class, action,
                "Expected a refusal containing: " + expectedPart);
        Check.isTrue(error instanceof ValidationException
                        || error instanceof BusinessRuleException,
                "Expected a validation or business-rule error but got "
                        + error.getClass().getSimpleName());
        Check.isTrue(error.getMessage().contains(expectedPart),
                "Message should contain \"" + expectedPart
                        + "\" but was: " + error.getMessage());
    }

    private int countUsers(UserService admin) throws SQLException {
        return admin.findAll().size();
    }

    private UserService serviceFor(int userId, String username, Role role,
                                   EnumSet<Permission> permissions) {
        User user = new User(userId, username, "H", "S", username, role, true,
                LocalDateTime.of(2026, 12, 1, 0, 0));
        Session session = new Session();
        session.start(user, permissions);
        return new UserService(userDao, permissionDao, settingDao, doctorDao,
                session, new AccessControl(session));
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // A leftover temp file is harmless.
        }
    }
}
