package com.careflow;

import com.careflow.dao.PermissionDao;
import com.careflow.dao.UserDao;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.DataAccessException;
import com.careflow.exception.ValidationException;
import com.careflow.model.User;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;
import com.careflow.service.AuthService;
import com.careflow.service.Session;
import com.careflow.util.PasswordHasher;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Tests AuthService without a database: the DAOs are replaced by small
 * subclasses that return prepared answers.
 */
public class AuthServiceTest implements TestCase {

    private static final String SALT = PasswordHasher.newSalt();
    private static final String HASH = PasswordHasher.hash("good-pass", SALT);

    @Override
    public String name() {
        return "AuthService";
    }

    @Override
    public void run() {

        // 1. Correct login starts the session with the role's permissions.
        Session session = new Session();
        AuthService service = serviceWith(true, session);

        User user = service.login("  Recep  ", "good-pass");
        Check.equalTo("recep", user.getUsername(), "Login returns the user");
        Check.isTrue(session.isLoggedIn(), "Session must start");
        Check.isTrue(session.has(Permission.PATIENT_MANAGE),
                "Session must hold the role's permissions");
        Check.isFalse(session.has(Permission.BILLING_MANAGE),
                "Session must not hold other permissions");

        // 2. Logout ends it.
        service.logout();
        Check.isFalse(session.isLoggedIn(), "Logout must end the session");

        // 3. Wrong password and unknown user give the same message.
        BusinessRuleException wrong = Check.expectThrows(
                BusinessRuleException.class,
                () -> service.login("recep", "bad-pass"),
                "Wrong password must be refused");
        BusinessRuleException unknown = Check.expectThrows(
                BusinessRuleException.class,
                () -> service.login("nobody", "good-pass"),
                "Unknown user must be refused");
        Check.equalTo(wrong.getMessage(), unknown.getMessage(),
                "Both failures must look the same");
        Check.isFalse(session.isLoggedIn(), "No session after a failed login");

        // 4. Blank input is a validation error.
        Check.expectThrows(ValidationException.class,
                () -> service.login("  ", "good-pass"), "Blank username");
        Check.expectThrows(ValidationException.class,
                () -> service.login("recep", ""), "Empty password");
        Check.expectThrows(ValidationException.class,
                () -> service.login(null, null), "Null input");

        // 5. A deactivated account cannot log in.
        AuthService inactive = serviceWith(false, new Session());
        BusinessRuleException disabled = Check.expectThrows(
                BusinessRuleException.class,
                () -> inactive.login("recep", "good-pass"),
                "Inactive account must be refused");
        Check.isTrue(disabled.getMessage().contains("deactivated"),
                "Message must explain the account is deactivated");

        // 6. A database failure becomes a DataAccessException.
        AuthService broken = new AuthService(new UserDao() {
            @Override
            public Optional<User> findByUsername(String username)
                    throws SQLException {
                throw new SQLException("disk error");
            }
        }, new PermissionDao(), new Session());
        Check.expectThrows(DataAccessException.class,
                () -> broken.login("recep", "good-pass"),
                "A SQL error must be wrapped");
    }

    private static AuthService serviceWith(boolean active, Session session) {

        UserDao userDao = new UserDao() {
            @Override
            public Optional<User> findByUsername(String username) {
                if (!username.equalsIgnoreCase("recep")) {
                    return Optional.empty();
                }
                return Optional.of(new User(1, "recep", HASH, SALT,
                        "Hana Adel", Role.RECEPTIONIST, active,
                        LocalDateTime.now()));
            }
        };

        PermissionDao permissionDao = new PermissionDao() {
            @Override
            public Set<Permission> findByRole(Role role) {
                return EnumSet.of(Permission.PATIENT_MANAGE,
                        Permission.APPOINTMENT_MANAGE);
            }
        };

        return new AuthService(userDao, permissionDao, session);
    }
}
