package com.careflow.service;

import com.careflow.model.User;
import com.careflow.model.enums.Permission;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Remembers who is logged in and what they are allowed to do.
 *
 * There is exactly one Session object, created in AppContext and shared
 * by every class that needs it. We pass it in through constructors
 * instead of using a global (static) variable, so tests can make their own.
 */
public class Session {

    // User and permissions are kept together in one immutable object,
    // so another thread can never see a user with the wrong permissions.
    private record Login(User user, Set<Permission> permissions) { }

    private volatile Login current;

    /** Starts a session for a user who has just logged in. */
    public void start(User user, Set<Permission> permissions) {
        Set<Permission> copy = EnumSet.noneOf(Permission.class);
        copy.addAll(permissions);
        current = new Login(user, Collections.unmodifiableSet(copy));
    }

    /** Ends the session (log out). */
    public void end() {
        current = null;
    }

    public boolean isLoggedIn() {
        return current != null;
    }

    public User getCurrentUser() {
        Login login = current;
        if (login == null) {
            throw new IllegalStateException("Nobody is logged in.");
        }
        return login.user();
    }

    public boolean has(Permission permission) {
        Login login = current;
        return login != null && login.permissions().contains(permission);
    }
}
