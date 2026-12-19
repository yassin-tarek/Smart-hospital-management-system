
package com.careflow.dao;

import com.careflow.database.DatabaseConnection;
import com.careflow.model.Doctor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class DoctorDao {

    // Shared SELECT query because doctor information comes
    // from both doctor and app_user tables.
    private static final String SELECT_DOCTOR =
            "SELECT " +
            "d.id, " +
            "d.user_id, " +
            "u.full_name, " +
            "d.phone, " +
            "d.department_id, " +
            "d.specialty, " +
            "d.consultation_fee, " +
            "d.slot_minutes, " +
            "d.is_active " +
            "FROM doctor d " +
            "JOIN app_user u ON d.user_id = u.id ";


    // 1. Add a new doctor
    public Doctor addDoctor(Doctor doctor) throws SQLException {

        if (doctor == null) {
            throw new IllegalArgumentException(
                    "Doctor cannot be null.");
        }

        if (doctor.getId() != 0) {
            throw new IllegalArgumentException(
                    "Only new doctors can be registered.");
        }

        String sql =
                "INSERT INTO doctor (" +
                "user_id, department_id, phone, specialty, " +
                "consultation_fee, slot_minutes" +
                ") " +
                "SELECT ?, ?, ?, ?, ?, ? " +
                "FROM app_user " +
                "WHERE id = ? AND role = 'DOCTOR' AND is_active = 1";

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, doctor.getUserId());
            statement.setInt(2, doctor.getDepartmentId());
            statement.setString(3, doctor.getPhone());
            statement.setString(4, doctor.getSpecialty());
            statement.setLong(5, doctor.getConsultationFee());
            statement.setInt(6, doctor.getSlotMinutes());
            statement.setInt(7, doctor.getUserId());

            int affectedRows = statement.executeUpdate();

            if (affectedRows == 0) {
                throw new SQLException(
                        "Doctor account was not found, is inactive, " +
                        "or does not have the DOCTOR role.");
            }

            // Get the generated doctor ID.
            try (PreparedStatement idStatement =
                         connection.prepareStatement(
                                 "SELECT last_insert_rowid()");

                 ResultSet idResult = idStatement.executeQuery()) {

                if (!idResult.next()) {
                    throw new SQLException(
                            "Could not retrieve the new doctor ID.");
                }

                int doctorId = idResult.getInt(1);

                // Retrieve and return the complete doctor record.
                return getDoctorById(connection, doctorId);
            }
        }
    }


    // 2. Get doctor by doctor ID
    public Doctor getDoctorById(int id) throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Doctor ID must be positive.");
        }

        try (Connection connection =
                     DatabaseConnection.getConnection()) {

            return getDoctorById(connection, id);
        }
    }


    // Internal method to retrieve doctor using an existing connection.
    private Doctor getDoctorById(
            Connection connection,
            int id) throws SQLException {

        String sql = SELECT_DOCTOR + "WHERE d.id = ?";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {
                    return mapDoctor(resultSet);
                }

                return null;
            }
        }
    }


    // 3. Get doctor by application user ID
    public Doctor getDoctorByUserId(int userId) throws SQLException {

        if (userId <= 0) {
            throw new IllegalArgumentException(
                    "User ID must be positive.");
        }

        String sql = SELECT_DOCTOR + "WHERE d.user_id = ?";

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {
                    return mapDoctor(resultSet);
                }

                return null;
            }
        }
    }


    // 4. Get all doctors
    public List<Doctor> getAllDoctors() throws SQLException {

        List<Doctor> doctors = new ArrayList<>();

        String sql = SELECT_DOCTOR + "ORDER BY u.full_name";

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql);

             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
                doctors.add(mapDoctor(resultSet));
            }
        }

        return doctors;
    }


    // 5. Update doctor information
    public boolean updateDoctor(Doctor doctor) throws SQLException {

        if (doctor == null) {
            throw new IllegalArgumentException(
                    "Doctor cannot be null.");
        }

        if (doctor.getId() <= 0) {
            throw new IllegalArgumentException(
                    "Invalid doctor ID.");
        }

        String sql =
                "UPDATE doctor SET " +
                "department_id = ?, " +
                "phone = ?, " +
                "specialty = ?, " +
                "consultation_fee = ?, " +
                "slot_minutes = ? " +
                "WHERE id = ?";

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, doctor.getDepartmentId());
            statement.setString(2, doctor.getPhone());
            statement.setString(3, doctor.getSpecialty());
            statement.setLong(4, doctor.getConsultationFee());
            statement.setInt(5, doctor.getSlotMinutes());
            statement.setInt(6, doctor.getId());

            return statement.executeUpdate() > 0;
        }
    }


    // 6. Deactivate doctor
    public boolean deactivateDoctor(int id) throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Doctor ID must be positive.");
        }

        String sql =
                "UPDATE doctor " +
                "SET is_active = 0 " +
                "WHERE id = ? AND is_active = 1";

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            return statement.executeUpdate() > 0;
        }
    }


    // 7. Search doctors by name, phone, or specialty
    public List<Doctor> searchDoctors(String keyword)
            throws SQLException {

        List<Doctor> doctors = new ArrayList<>();

        if (keyword == null || keyword.isBlank()) {
            return doctors;
        }

        String sql = SELECT_DOCTOR +
                "WHERE u.full_name LIKE ? " +
                "OR d.phone LIKE ? " +
                "OR d.specialty LIKE ? " +
                "ORDER BY u.full_name";

        String searchPattern = "%" + keyword.trim() + "%";

        try (Connection connection =
                     DatabaseConnection.getConnection();

             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, searchPattern);
            statement.setString(2, searchPattern);
            statement.setString(3, searchPattern);

            try (ResultSet resultSet = statement.executeQuery()) {

                while (resultSet.next()) {
                    doctors.add(mapDoctor(resultSet));
                }
            }
        }

        return doctors;
    }


    // Map database record to Doctor object
    private Doctor mapDoctor(ResultSet resultSet)
            throws SQLException {

        return new Doctor(
                resultSet.getInt("id"),
                resultSet.getInt("user_id"),
                resultSet.getString("full_name"),
                resultSet.getString("phone"),
                resultSet.getInt("department_id"),
                resultSet.getString("specialty"),
                resultSet.getLong("consultation_fee"),
                resultSet.getInt("slot_minutes"),
                resultSet.getInt("is_active") == 1
        );
    }
}
