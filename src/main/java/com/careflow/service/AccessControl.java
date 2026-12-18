package com.careflow.service;

import com.careflow.exception.UnauthorizedException;
import com.careflow.model.enums.Permission;

import java.util.Collection;

/**
 * The single place where permission rules are decided.
 * Screens use can... to decide what to show.
 * Services use require() to refuse an operation.
 */
public class AccessControl {

    private final Session session;

    public AccessControl(Session session) {
        this.session = session;
    }

    /** True when the current user holds this permission. */
    public boolean can(Permission permission) {
        return session.has(permission);
    }

    /**
     * True when the current user holds at least one of the permissions.
     * An empty collection means "any logged-in user".
     */
    public boolean canAny(Collection<Permission> permissions) {
        if (!session.isLoggedIn()) {
            return false;
        }
        if (permissions.isEmpty()) {
            return true;
        }
        for (Permission permission : permissions) {
            if (session.has(permission)) {
                return true;
            }
        }
        return false;
    }

    /** Stops the operation when the permission is missing. */
    public void require(Permission permission) {
        if (!can(permission)) {
            throw new UnauthorizedException(
                    "You do not have permission to do this.");
        }
    }
}
