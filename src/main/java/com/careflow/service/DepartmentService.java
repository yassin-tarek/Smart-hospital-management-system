
package com.careflow.service;

import com.careflow.dao.DepartmentDao;
import com.careflow.model.Department;

import java.sql.SQLException;
import java.util.List;

public class DepartmentService {

    private final DepartmentDao departmentDao;

    // Constructor
    public DepartmentService() {
        this.departmentDao = new DepartmentDao();
    }

    // 1. Register a new department
    public Department registerDepartment(Department department)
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

        return departmentDao.addDepartment(department);
    }

    // 2. Get department by ID
    public Department getDepartmentById(int id)
            throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Department ID must be positive."
            );
        }

        return departmentDao.getDepartmentById(id);
    }

    // 3. Get all departments
    public List<Department> getAllDepartments()
            throws SQLException {

        return departmentDao.getAllDepartments();
    }

    // 4. Get active departments only
    public List<Department> getActiveDepartments()
            throws SQLException {

        return departmentDao.getActiveDepartments();
    }

    // 5. Update department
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

        Department existingDepartment =
                departmentDao.getDepartmentById(department.getId());

        if (existingDepartment == null) {
            return false;
        }

        if (!existingDepartment.isActive()) {
            throw new IllegalStateException(
                    "Cannot update an inactive department."
            );
        }

        return departmentDao.updateDepartment(department);
    }

    // 6. Deactivate department
    public boolean deactivateDepartment(int id)
            throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Department ID must be positive."
            );
        }

        Department existingDepartment =
                departmentDao.getDepartmentById(id);

        if (existingDepartment == null || !existingDepartment.isActive()) {
            return false;
        }

        // Prevent deactivation if active doctors belong to this department
        if (hasActiveDoctors(id)) {
            throw new IllegalStateException(
                    "Cannot deactivate a department that has active doctors."
            );
        }

        return departmentDao.deactivateDepartment(id);
    }

    // 7. Search departments
    public List<Department> searchDepartments(String keyword)
            throws SQLException {

        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }

        return departmentDao.searchDepartments(keyword.trim());
    }

    // Check whether a department has active doctors
    private boolean hasActiveDoctors(int departmentId)
            throws SQLException {

        String sql = """
                SELECT COUNT(*)
                FROM doctor
                WHERE department_id = ?
                  AND is_active = 1
                """;

        try (var connection =
                     com.careflow.database.DatabaseConnection.getConnection();

             var statement = connection.prepareStatement(sql)) {

            statement.setInt(1, departmentId);

            try (var resultSet = statement.executeQuery()) {

                return resultSet.next() && resultSet.getInt(1) > 0;
            }
        }
    }
}
