package com.careflow.dao;

import com.careflow.database.DatabaseConnection;
import com.careflow.model.User;
import com.careflow.model.enums.Role;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * All SQL for the app_user table.
 * Each method opens a connection, runs one statement and closes it.
 */
public class UserDao {

    // 1. Find a user by username (not case sensitive)
    public Optional<User> findByUsername(String username) throws SQLException {

        String sql = """
                SELECT *
                FROM app_user
                WHERE username = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapUser(resultSet));
                }
            }
        }

        return Optional.empty();
    }

    // 2. Add a new user and return its generated ID
    public int insert(
            String username,
            String passwordHash,
            String salt,
            String fullName,
            Role role) throws SQLException {

        String sql = """
                INSERT INTO app_user (
                    username,
                    password_hash,
                    salt,
                    full_name,
                    role
                )
                VALUES (?, ?, ?, ?, ?)
                """;

        try (Connection connection = DatabaseConnection.getConnection()) {

            try (PreparedStatement statement =
                         connection.prepareStatement(sql)) {

                statement.setString(1, username);
                statement.setString(2, passwordHash);
                statement.setString(3, salt);
                statement.setString(4, fullName);
                statement.setString(5, role.name());

                statement.executeUpdate();
            }

            // Retrieve generated ID (same connection)
            try (PreparedStatement statement =
                         connection.prepareStatement(
                                 "SELECT last_insert_rowid()");
                 ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    throw new SQLException("Could not retrieve user ID.");
                }

                return resultSet.getInt(1);
            }
        }
    }

    // 3. Replace the password of an existing user
    public void updatePassword(
            int userId,
            String passwordHash,
            String salt) throws SQLException {

        String sql = """
                UPDATE app_user
                SET password_hash = ?, salt = ?
                WHERE id = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, passwordHash);
            statement.setString(2, salt);
            statement.setInt(3, userId);

            statement.executeUpdate();
        }
    }

    // Converts one row into a User object
    private User mapUser(ResultSet resultSet) throws SQLException {

        LocalDateTime createdAt = Timestamp
                .valueOf(resultSet.getString("created_at"))
                .toLocalDateTime();

        return new User(
                resultSet.getInt("id"),
                resultSet.getString("username"),
                resultSet.getString("password_hash"),
                resultSet.getString("salt"),
                resultSet.getString("full_name"),
                Role.valueOf(resultSet.getString("role")),
                resultSet.getInt("is_active") == 1,
                createdAt
        );
    }
}
