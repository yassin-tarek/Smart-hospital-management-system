package com.careflow.model;

import com.careflow.model.enums.Role;

import java.time.LocalDateTime;

/**
 * A login account (one row of the app_user table).
 * Doctors, receptionists and so on are all users with different roles.
 */
public class User {

    private final int id;
    private final String username;
    private final String passwordHash;
    private final String salt;
    private final String fullName;
    private final Role role;
    private final boolean active;
    private final LocalDateTime createdAt;

    // Constructor for retrieving an existing user from the database
    public User(
            int id,
            String username,
            String passwordHash,
            String salt,
            String fullName,
            Role role,
            boolean active,
            LocalDateTime createdAt) {

        if (id <= 0) {
            throw new IllegalArgumentException("User ID must be positive.");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username is required.");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("Password hash is required.");
        }
        if (salt == null || salt.isBlank()) {
            throw new IllegalArgumentException("Salt is required.");
        }
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Full name is required.");
        }
        if (role == null) {
            throw new IllegalArgumentException("Role is required.");
        }

        this.id = id;
        this.username = username.trim();
        this.passwordHash = passwordHash;
        this.salt = salt;
        this.fullName = fullName.trim();
        this.role = role;
        this.active = active;
        this.createdAt = createdAt;
    }

    // Getters
    public int getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getSalt() {
        return salt;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    // The hash and salt are left out on purpose, so they never reach a log.
    @Override
    public String toString() {
        return username + " (" + role + ")";
    }
}
