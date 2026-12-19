package com.careflow.service;

import com.careflow.dao.DoctorDao;
import com.careflow.dao.PermissionDao;
import com.careflow.dao.SettingDao;
import com.careflow.dao.UserDao;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.ValidationException;
import com.careflow.model.User;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;
import com.careflow.util.PasswordHasher;

import java.sql.SQLException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Staff accounts, what each role may do, and system settings.
 * Only users with ADMIN_MANAGE may use it.
 *
 * Besides the usual input checks, it protects the system from lock-out:
 * you cannot switch off your own account, change your own role, or remove
 * the last active administrator.
 */
public class UserService {

    public static final int MAX_MISSED_CALLS_LIMIT = 10;

    private static final String MAX_MISSED_CALLS_KEY = "max_missed_calls";
    private static final int DEFAULT_MAX_MISSED_CALLS = 3;
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._]{3,30}");

    private final UserDao userDao;
    private final PermissionDao permissionDao;
    private final SettingDao settingDao;
    private final DoctorDao doctorDao;
    private final Session session;
    private final AccessControl access;

    public UserService(
            UserDao userDao,
            PermissionDao permissionDao,
            SettingDao settingDao,
            DoctorDao doctorDao,
            Session session,
            AccessControl access) {

        this.userDao = userDao;
        this.permissionDao = permissionDao;
        this.settingDao = settingDao;
        this.doctorDao = doctorDao;
        this.session = session;
        this.access = access;
    }

    // ---------- accounts ----------

    public List<User> findAll() throws SQLException {
        access.require(Permission.ADMIN_MANAGE);
        return userDao.findAll();
    }

    public User create(String username, String password,
                       String fullName, Role role) throws SQLException {

        access.require(Permission.ADMIN_MANAGE);

        String cleanUsername = username == null ? "" : username.trim();
        if (!USERNAME.matcher(cleanUsername).matches()) {
            throw new ValidationException(
                    "Username must be 3 to 30 letters, digits, dots or underscores.");
        }
        requirePassword(password);
        String cleanName = requireName(fullName);
        requireRole(role);

        if (userDao.findByUsername(cleanUsername).isPresent()) {
            throw new ValidationException("That username is already taken.");
        }

        // Hashing is slow on purpose, so callers run this off the UI thread.
        String salt = PasswordHasher.newSalt();
        String hash = PasswordHasher.hash(password, salt);

        userDao.insert(cleanUsername, hash, salt, cleanName, role);

        return userDao.findByUsername(cleanUsername).orElseThrow();
    }

    public void update(int userId, String fullName, Role role)
            throws SQLException {

        access.require(Permission.ADMIN_MANAGE);

        User user = requireUser(userId);
        String cleanName = requireName(fullName);
        requireRole(role);

        if (role != user.getRole()) {
            if (isCurrentUser(user)) {
                throw new BusinessRuleException("You cannot change your own role.");
            }
            if (doctorDao.getDoctorByUserId(userId) != null) {
                throw new BusinessRuleException(
                        "This user has a doctor profile, so the role cannot change.");
            }
            requireAnotherAdminIfLosingOne(user);
        }

        userDao.updateProfile(userId, cleanName, role);
    }

    public void resetPassword(int userId, String newPassword)
            throws SQLException {

        access.require(Permission.ADMIN_MANAGE);

        requireUser(userId);
        requirePassword(newPassword);

        String salt = PasswordHasher.newSalt();
        userDao.updatePassword(userId, PasswordHasher.hash(newPassword, salt), salt);
    }

    public void setActive(int userId, boolean active) throws SQLException {

        access.require(Permission.ADMIN_MANAGE);

        User user = requireUser(userId);

        if (!active) {
            if (isCurrentUser(user)) {
                throw new BusinessRuleException(
                        "You cannot deactivate your own account.");
            }
            requireAnotherAdminIfLosingOne(user);
        }

        userDao.setActive(userId, active);
    }

    // ---------- what each role may do ----------

    public Set<Permission> getPermissions(Role role) throws SQLException {
        access.require(Permission.ADMIN_MANAGE);
        requireRole(role);
        return permissionDao.findByRole(role);
    }

    /** Takes effect the next time users of that role log in. */
    public void setPermissions(Role role, Set<Permission> permissions)
            throws SQLException {

        access.require(Permission.ADMIN_MANAGE);
        requireRole(role);

        if (permissions == null) {
            throw new ValidationException("Permissions are required.");
        }
        if (role == Role.ADMIN && !permissions.contains(Permission.ADMIN_MANAGE)) {
            throw new BusinessRuleException(
                    "The administrator role must keep the Administration permission.");
        }

        Set<Permission> copy = EnumSet.noneOf(Permission.class);
        copy.addAll(permissions);
        permissionDao.replaceForRole(role, copy);
    }

    // ---------- settings ----------

    public int getMaxMissedCalls() throws SQLException {

        access.require(Permission.ADMIN_MANAGE);

        String stored = settingDao.get(MAX_MISSED_CALLS_KEY).orElse(null);
        if (stored == null) {
            return DEFAULT_MAX_MISSED_CALLS;
        }
        try {
            return Integer.parseInt(stored.trim());
        } catch (NumberFormatException e) {
            return DEFAULT_MAX_MISSED_CALLS;
        }
    }

    public void saveMaxMissedCalls(int value) throws SQLException {

        access.require(Permission.ADMIN_MANAGE);

        if (value < 1 || value > MAX_MISSED_CALLS_LIMIT) {
            throw new ValidationException(
                    "Missed calls before no-show must be between 1 and "
                            + MAX_MISSED_CALLS_LIMIT + ".");
        }
        settingDao.put(MAX_MISSED_CALLS_KEY, String.valueOf(value));
    }

    // ---------- helpers ----------

    private User requireUser(int userId) throws SQLException {
        return userDao.findAll().stream()
                .filter(user -> user.getId() == userId)
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException("User not found."));
    }

    private boolean isCurrentUser(User user) {
        return session.getCurrentUser().getId() == user.getId();
    }

    // Stops any change that would leave the system without an active admin.
    private void requireAnotherAdminIfLosingOne(User user) throws SQLException {

        if (user.getRole() != Role.ADMIN || !user.isActive()) {
            return;
        }

        long activeAdmins = userDao.findAll().stream()
                .filter(u -> u.getRole() == Role.ADMIN && u.isActive())
                .count();

        if (activeAdmins <= 1) {
            throw new BusinessRuleException(
                    "At least one active administrator is required.");
        }
    }

    private static String requireName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            throw new ValidationException("Full name is required.");
        }
        return fullName.trim();
    }

    private static void requireRole(Role role) {
        if (role == null) {
            throw new ValidationException("Choose a role.");
        }
    }

    private static void requirePassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new ValidationException("The password must have at least "
                    + MIN_PASSWORD_LENGTH + " characters.");
        }
    }
}
