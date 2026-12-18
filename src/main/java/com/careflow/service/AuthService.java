package com.careflow.service;

import com.careflow.dao.PermissionDao;
import com.careflow.dao.UserDao;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.DataAccessException;
import com.careflow.exception.ValidationException;
import com.careflow.model.User;
import com.careflow.model.enums.Permission;
import com.careflow.util.PasswordHasher;

import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;

/** Login and logout rules. It knows nothing about JavaFX. */
public class AuthService {

    // One message for "unknown user" and "wrong password", so an attacker
    // cannot find out which usernames exist.
    private static final String INVALID_LOGIN =
            "Invalid username or password.";

    // Used to spend the same time on unknown usernames as on real ones.
    private static final String DUMMY_SALT = PasswordHasher.newSalt();
    private static final String DUMMY_HASH = "not-a-real-hash";

    private final UserDao userDao;
    private final PermissionDao permissionDao;
    private final Session session;

    public AuthService(
            UserDao userDao,
            PermissionDao permissionDao,
            Session session) {

        this.userDao = userDao;
        this.permissionDao = permissionDao;
        this.session = session;
    }

    /** Checks the credentials and starts the session. */
    public User login(String username, String password) {

        if (username == null || username.isBlank()) {
            throw new ValidationException("Enter your username.");
        }
        if (password == null || password.isEmpty()) {
            throw new ValidationException("Enter your password.");
        }

        try {
            Optional<User> found = userDao.findByUsername(username.trim());

            if (found.isEmpty()) {
                PasswordHasher.matches(password, DUMMY_SALT, DUMMY_HASH);
                throw new BusinessRuleException(INVALID_LOGIN);
            }

            User user = found.get();

            if (!PasswordHasher.matches(
                    password, user.getSalt(), user.getPasswordHash())) {
                throw new BusinessRuleException(INVALID_LOGIN);
            }

            // Only said after the password is correct.
            if (!user.isActive()) {
                throw new BusinessRuleException(
                        "This account is deactivated. "
                                + "Please contact the administrator.");
            }

            Set<Permission> permissions =
                    permissionDao.findByRole(user.getRole());

            session.start(user, permissions);
            return user;

        } catch (SQLException e) {
            throw new DataAccessException(
                    "The user database could not be read. "
                            + "Please try again.", e);
        }
    }

    /** Ends the session. */
    public void logout() {
        session.end();
    }
}
