
package com.careflow.service;

import com.careflow.database.DatabaseConnection;
import com.careflow.database.DatabaseInitializer;
import com.careflow.model.Doctor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class DoctorServiceTest {

    public static void main(String[] args) throws SQLException {

        System.out.println("===== DOCTOR SERVICE TESTS =====");

        DatabaseInitializer.initialize();

        DoctorService doctorService = new DoctorService();

        int userId = 0;
        int doctorId = 0;

        try {
            // 1. Create a temporary DOCTOR account
            String uniqueId = String.valueOf(System.currentTimeMillis());

            userId = createTestUser(uniqueId);

            // 2. Get an existing active department
            int departmentId = getDepartmentId("Cardiology");

            // 3. Create a new Doctor object
            Doctor newDoctor = new Doctor(
                    userId,
                    "Test Doctor " + uniqueId,
                    "01000000000",
                    departmentId,
                    "Cardiology",
                    15000,
                    30
            );

            // 4. Register the doctor
            Doctor savedDoctor = doctorService.registerDoctor(newDoctor);

            doctorId = savedDoctor.getId();

            check(doctorId > 0, "Doctor registration failed.");

            System.out.println("Register Doctor: PASSED");

            // 5. Get doctor by doctor ID
            Doctor foundDoctor = doctorService.getDoctorById(doctorId);

            check(foundDoctor != null, "Doctor was not found by ID.");
            check(foundDoctor.getId() == doctorId,
                    "Incorrect doctor returned.");

            System.out.println("Get Doctor By ID: PASSED");

            // 6. Get doctor by user ID
            Doctor doctorByUserId =
                    doctorService.getDoctorByUserId(userId);

            check(doctorByUserId != null,
                    "Doctor was not found by user ID.");

            check(doctorByUserId.getId() == doctorId,
                    "Incorrect doctor returned by user ID.");

            System.out.println("Get Doctor By User ID: PASSED");

            // 7. Get all doctors
            List<Doctor> allDoctors = doctorService.getAllDoctors();

            check(containsDoctor(allDoctors, doctorId),
                    "Doctor was not found in all doctors.");

            System.out.println("Get All Doctors: PASSED");

            // 8. Get active doctors
            List<Doctor> activeDoctors =
                    doctorService.getActiveDoctors();

            check(containsDoctor(activeDoctors, doctorId),
                    "Doctor was not found in active doctors.");

            System.out.println("Get Active Doctors: PASSED");

            // 9. Update doctor information
            Doctor updatedDoctor = new Doctor(
                    doctorId,
                    userId,
                    "Test Doctor " + uniqueId,
                    "01000000000",
                    departmentId,
                    "Updated Cardiology",
                    20000,
                    45,
                    true
            );

            boolean updated = doctorService.updateDoctor(updatedDoctor);

            check(updated, "Doctor update failed.");

            Doctor doctorAfterUpdate =
                    doctorService.getDoctorById(doctorId);

            check(doctorAfterUpdate.getSpecialty()
                    .equals("Updated Cardiology"),
                    "Doctor specialty was not updated.");

            check(doctorAfterUpdate.getConsultationFee() == 20000,
                    "Doctor consultation fee was not updated.");

            System.out.println("Update Doctor: PASSED");

            // 10. Search for doctor
            List<Doctor> searchResults =
                    doctorService.searchDoctors(uniqueId);

            check(containsDoctor(searchResults, doctorId),
                    "Doctor was not found in search results.");

            System.out.println("Search Doctors: PASSED");

            // 11. Deactivate doctor
            boolean deactivated =
                    doctorService.deactivateDoctor(doctorId);

            check(deactivated, "Doctor deactivation failed.");

            Doctor inactiveDoctor =
                    doctorService.getDoctorById(doctorId);

            check(inactiveDoctor != null && !inactiveDoctor.isActive(),
                    "Doctor should be inactive.");

            System.out.println("Deactivate Doctor: PASSED");

            // 12. Try updating an inactive doctor
            boolean inactiveUpdateRejected = false;

            try {
                doctorService.updateDoctor(updatedDoctor);
            } catch (IllegalStateException e) {
                inactiveUpdateRejected = true;
            }

            check(inactiveUpdateRejected,
                    "Updating an inactive doctor should be rejected.");

            System.out.println("Reject Update Inactive Doctor: PASSED");

            // 13. Try deactivating the doctor again
            boolean deactivatedAgain =
                    doctorService.deactivateDoctor(doctorId);

            check(!deactivatedAgain,
                    "Doctor should not be deactivated twice.");

            System.out.println("Repeated Deactivation: PASSED");

        } finally {

            // Clean up test data
            if (doctorId > 0) {
                doctorService.deactivateDoctor(doctorId);
            }

            if (userId > 0) {
                deactivateTestUser(userId);
            }
        }

        System.out.println("================================");
        System.out.println("All Doctor Service Tests Passed!");
    }

    // Check whether a list contains a doctor with a specific ID
    private static boolean containsDoctor(
            List<Doctor> doctors,
            int doctorId) {

        for (Doctor doctor : doctors) {
            if (doctor.getId() == doctorId) {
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

    // Find an existing active department
    private static int getDepartmentId(String departmentName)
            throws SQLException {

        String sql = """
                SELECT id
                FROM department
                WHERE name = ? AND is_active = 1
                """;

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, departmentName);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {
                    return resultSet.getInt("id");
                }
            }
        }

        throw new SQLException(
                "Active department not found: " + departmentName
        );
    }

    // Deactivate the temporary user account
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
