
package com.careflow.dao;

import com.careflow.database.DatabaseConnection;
import com.careflow.model.Department;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class DepartmentDao {

    // Shared SELECT query
    private static final String SELECT_DEPARTMENT =
            "SELECT id, name, description, is_active " +
            "FROM department ";

    // 1. Add a new department
    public Department addDepartment(Department department)
            throws SQLException {

        if (department == null) {
            throw new IllegalArgumentException(
                    "Department cannot be null."
            );
        }

        if (department.getId() != 0) {
            throw new IllegalArgumentException(
                    "New department must not have an ID."
            );
        }

        String sql = """
                INSERT INTO department (name, description)
                VALUES (?, ?)
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, department.getName());
            statement.setString(2, department.getDescription());

            statement.executeUpdate();

            // Retrieve generated ID using the same connection
            try (Statement idStatement =
                         connection.createStatement();

                 ResultSet resultSet =
                         idStatement.executeQuery(
                                 "SELECT last_insert_rowid()"
                         )) {

                if (resultSet.next()) {
                    int departmentId = resultSet.getInt(1);

                    return getDepartmentById(
                            connection,
                            departmentId
                    );
                }
            }
        }

        throw new SQLException(
                "Failed to retrieve the newly created department."
        );
    }

    // 2. Get department by ID
    public Department getDepartmentById(int id)
            throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Department ID must be positive."
            );
        }

        try (Connection connection =
                     DatabaseConnection.getConnection()) {

            return getDepartmentById(connection, id);
        }
    }

    // Private helper to retrieve department using an existing connection
    private Department getDepartmentById(
            Connection connection,
            int id) throws SQLException {

        String sql = SELECT_DEPARTMENT + "WHERE id = ?";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {
                    return mapDepartment(resultSet);
                }
            }
        }

        return null;
    }

    // 3. Get all departments (including inactive)
    public List<Department> getAllDepartments()
            throws SQLException {

        String sql = SELECT_DEPARTMENT + "ORDER BY name";

        List<Department> departments = new ArrayList<>();

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql);

             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
                departments.add(mapDepartment(resultSet));
            }
        }

        return departments;
    }

    // 4. Get active departments only
    public List<Department> getActiveDepartments()
            throws SQLException {

        String sql = SELECT_DEPARTMENT +
                "WHERE is_active = 1 ORDER BY name";

        List<Department> departments = new ArrayList<>();

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql);

             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
                departments.add(mapDepartment(resultSet));
            }
        }

        return departments;
    }

    // 5. Update department information
    public boolean updateDepartment(Department department)
            throws SQLException {

        if (department == null) {
            throw new IllegalArgumentException(
                    "Department cannot be null."
            );
        }

        if (department.getId() <= 0) {
            throw new IllegalArgumentException(
                    "Department ID must be positive."
            );
        }

        String sql = """
                UPDATE department
                SET name = ?, description = ?
                WHERE id = ?
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, department.getName());
            statement.setString(2, department.getDescription());
            statement.setInt(3, department.getId());

            return statement.executeUpdate() > 0;
        }
    }

    // 6. Deactivate department (soft delete)
    public boolean deactivateDepartment(int id)
            throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Department ID must be positive."
            );
        }

        String sql = """
                UPDATE department
                SET is_active = 0
                WHERE id = ? AND is_active = 1
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            return statement.executeUpdate() > 0;
        }
    }

    // 7. Search departments by name or description
    public List<Department> searchDepartments(String keyword)
            throws SQLException {

        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }

        String sql = SELECT_DEPARTMENT +
                """
                WHERE name LIKE ? COLLATE NOCASE
                   OR description LIKE ? COLLATE NOCASE
                ORDER BY name
                """;

        List<Department> departments = new ArrayList<>();

        String searchPattern = "%" + keyword.trim() + "%";

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, searchPattern);
            statement.setString(2, searchPattern);

            try (ResultSet resultSet = statement.executeQuery()) {

                while (resultSet.next()) {
                    departments.add(mapDepartment(resultSet));
                }
            }
        }

        return departments;
    }

    // Convert database record into Department object
    private Department mapDepartment(ResultSet resultSet)
            throws SQLException {

        return new Department(
                resultSet.getInt("id"),
                resultSet.getString("name"),
                resultSet.getString("description"),
                resultSet.getInt("is_active") == 1
        );
    }
}
