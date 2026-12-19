
package com.careflow.service;

import com.careflow.database.DatabaseConnection;
import com.careflow.database.DatabaseInitializer;
import com.careflow.model.Department;
import com.careflow.model.Doctor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class DepartmentServiceTest {

    public static void main(String[] args) throws SQLException {

        System.out.println("===== DEPARTMENT SERVICE TESTS =====");

        DatabaseInitializer.initialize();

        DepartmentService departmentService =
                new DepartmentService();

        DoctorService doctorService = new DoctorService();

        int departmentId = 0;
        int userId = 0;
        int doctorId = 0;

        try {
            // 1. Generate a unique name for test data
            String uniqueId =
                    String.valueOf(System.currentTimeMillis());

            String departmentName =
                    "Test Department " + uniqueId;

            // 2. Register a new department
            Department newDepartment = new Department(
                    departmentName,
                    "Department created for testing."
            );

            Department savedDepartment =
                    departmentService.registerDepartment(newDepartment);

            departmentId = savedDepartment.getId();

            check(departmentId > 0,
                    "Department registration failed.");

            System.out.println("Register Department: PASSED");

            // 3. Get department by ID
            Department foundDepartment =
                    departmentService.getDepartmentById(departmentId);

            check(foundDepartment != null,
                    "Department was not found.");

            check(foundDepartment.getId() == departmentId,
                    "Incorrect department returned.");

            System.out.println("Get Department By ID: PASSED");

            // 4. Get all departments
            List<Department> allDepartments =
                    departmentService.getAllDepartments();

            check(containsDepartment(allDepartments, departmentId),
                    "Department was not found in all departments.");

            System.out.println("Get All Departments: PASSED");

            // 5. Get active departments
            List<Department> activeDepartments =
                    departmentService.getActiveDepartments();

            check(containsDepartment(activeDepartments, departmentId),
                    "Department was not found in active departments.");

            System.out.println("Get Active Departments: PASSED");

            // 6. Update department
            String updatedName =
                    "Updated Department " + uniqueId;

            Department updatedDepartment = new Department(
                    departmentId,
                    updatedName,
                    "Updated department description.",
                    true
            );

            boolean updated =
                    departmentService.updateDepartment(updatedDepartment);

            check(updated, "Department update failed.");

            Department departmentAfterUpdate =
                    departmentService.getDepartmentById(departmentId);

            check(departmentAfterUpdate.getName().equals(updatedName),
                    "Department name was not updated.");

            check(departmentAfterUpdate.getDescription().equals(
                    "Updated department description."),
                    "Department description was not updated.");

            System.out.println("Update Department: PASSED");

            // 7. Search department
            List<Department> searchResults =
                    departmentService.searchDepartments(uniqueId);

            check(containsDepartment(searchResults, departmentId),
                    "Department was not found in search results.");

            System.out.println("Search Departments: PASSED");

            // 8. Create a temporary doctor account
            userId = createTestUser(uniqueId);

            // 9. Register a doctor in this department
            Doctor newDoctor = new Doctor(
                    userId,
                    "Test Doctor " + uniqueId,
                    "01000000000",
                    departmentId,
                    "Testing",
                    10000,
                    30
            );

            Doctor savedDoctor =
                    doctorService.registerDoctor(newDoctor);

            doctorId = savedDoctor.getId();

            check(doctorId > 0,
                    "Test doctor registration failed.");

            System.out.println("Register Test Doctor: PASSED");

            // 10. Try to deactivate department with an active doctor
            boolean deactivationRejected = false;

            try {
                departmentService.deactivateDepartment(departmentId);

            } catch (IllegalStateException e) {
                deactivationRejected = true;
            }

            check(deactivationRejected,
                    "Department with active doctors should not be deactivated.");

            System.out.println(
                    "Prevent Deactivation With Active Doctors: PASSED"
            );

            // 11. Deactivate the doctor
            boolean doctorDeactivated =
                    doctorService.deactivateDoctor(doctorId);

            check(doctorDeactivated,
                    "Test doctor deactivation failed.");

            System.out.println("Deactivate Test Doctor: PASSED");

            // 12. Now deactivate the department
            boolean departmentDeactivated =
                    departmentService.deactivateDepartment(departmentId);

            check(departmentDeactivated,
                    "Department deactivation failed.");

            Department inactiveDepartment =
                    departmentService.getDepartmentById(departmentId);

            check(inactiveDepartment != null
                            && !inactiveDepartment.isActive(),
                    "Department should be inactive.");

            System.out.println("Deactivate Department: PASSED");

            // 13. Try updating an inactive department
            boolean inactiveUpdateRejected = false;

            try {
                departmentService.updateDepartment(updatedDepartment);

            } catch (IllegalStateException e) {
                inactiveUpdateRejected = true;
            }

            check(inactiveUpdateRejected,
                    "Updating an inactive department should be rejected.");

            System.out.println("Reject Update Inactive Department: PASSED");

            // 14. Try deactivating the department again
            boolean deactivatedAgain =
                    departmentService.deactivateDepartment(departmentId);

            check(!deactivatedAgain,
                    "Department should not be deactivated twice.");

            System.out.println("Repeated Deactivation: PASSED");

        } finally {

            // Clean up test data
            // Deactivate doctor before department
            if (doctorId > 0) {
                doctorService.deactivateDoctor(doctorId);
            }

            if (departmentId > 0) {
                departmentService.deactivateDepartment(departmentId);
            }

            if (userId > 0) {
                deactivateTestUser(userId);
            }
        }

        System.out.println("==================================");
        System.out.println("All Department Service Tests Passed!");
    }

    // Check whether a list contains a department with a specific ID
    private static boolean containsDepartment(
            List<Department> departments,
            int departmentId) {

        for (Department department : departments) {

            if (department.getId() == departmentId) {
                return true;
            }
        }

        return false;
    }

    // Create a temporary DOCTOR account
    private static int createTestUser(String uniqueId)
            throws SQLException {

        String sql = """
                INSERT INTO app_user (
                    username,
                    password_hash,
                    salt,
                    full_name,
                    role
                )
                VALUES (?, ?, ?, ?, 'DOCTOR')
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, "testdoctor" + uniqueId);
            statement.setString(2, "test_hash");
            statement.setString(3, "test_salt");
            statement.setString(4, "Test Doctor " + uniqueId);

            statement.executeUpdate();

            try (PreparedStatement idStatement =
                         connection.prepareStatement(
                                 "SELECT last_insert_rowid()"
                         );

                 ResultSet resultSet = idStatement.executeQuery()) {

                if (resultSet.next()) {
                    return resultSet.getInt(1);
                }
            }
        }

        throw new SQLException("Could not create test user.");
    }

    // Deactivate temporary user account
    private static void deactivateTestUser(int userId)
            throws SQLException {

        String sql = """
                UPDATE app_user
                SET is_active = 0
                WHERE id = ?
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, userId);
            statement.executeUpdate();
        }
    }

    // Simple assertion helper
    private static void check(boolean condition, String message) {

        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
