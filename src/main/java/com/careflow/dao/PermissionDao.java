package com.careflow.dao;

import com.careflow.database.DatabaseConnection;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Set;

/** All SQL for the role_permission table. */
public class PermissionDao {

    // 1. All permissions that a role holds
    public Set<Permission> findByRole(Role role) throws SQLException {

        String sql = """
                SELECT permission
                FROM role_permission
                WHERE role = ?
                """;

        Set<Permission> permissions = EnumSet.noneOf(Permission.class);

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, role.name());

            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String name = resultSet.getString("permission");
                    try {
                        permissions.add(Permission.valueOf(name));
                    } catch (IllegalArgumentException e) {
                        // A row we do not understand must never grant access.
                        System.err.println("Ignoring unknown permission: " + name);
                    }
                }
            }
        }

        return permissions;
    }

    // 2. Give a permission to a role (does nothing if it already has it)
    public void grant(Role role, Permission permission) throws SQLException {

        String sql = """
                INSERT OR IGNORE INTO role_permission (role, permission)
                VALUES (?, ?)
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, role.name());
            statement.setString(2, permission.name());

            statement.executeUpdate();
        }
    }

    // 3. Replace everything a role may do, all or nothing
    public void replaceForRole(Role role, Set<Permission> permissions)
            throws SQLException {

        try (Connection connection = DatabaseConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM role_permission WHERE role = ?")) {
                    delete.setString(1, role.name());
                    delete.executeUpdate();
                }

                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO role_permission (role, permission) "
                                + "VALUES (?, ?)")) {
                    for (Permission permission : permissions) {
                        insert.setString(1, role.name());
                        insert.setString(2, permission.name());
                        insert.executeUpdate();
                    }
                }

                connection.commit();

            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }
}
