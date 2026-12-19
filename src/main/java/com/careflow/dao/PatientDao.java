package com.careflow.dao;

import com.careflow.database.DatabaseConnection;
import com.careflow.model.Patient;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

import java.util.ArrayList;
import java.util.List;

public class PatientDao {

    // 1. Add a new patient
    public Patient addPatient(Patient patient) throws SQLException {

        String sql = """
                INSERT INTO patient (
                    full_name,
                    phone,
                    address,
                    date_of_birth,
                    emergency_name,
                    emergency_phone,
                    allergies
                )
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;

        try (Connection connection = DatabaseConnection.getConnection()) {

            try (PreparedStatement statement =
                         connection.prepareStatement(sql)) {

                statement.setString(1, patient.getFullName());
                statement.setString(2, patient.getPhone());
                statement.setString(3, patient.getAddress());
                statement.setString(4, patient.getDateOfBirth().toString());
                statement.setString(5, patient.getEmergencyName());
                statement.setString(6, patient.getEmergencyPhone());
                statement.setString(7, patient.getAllergies());

                statement.executeUpdate();
            }

            // Retrieve generated ID
            int generatedId;

            try (PreparedStatement statement =
                         connection.prepareStatement(
                                 "SELECT last_insert_rowid()");
                 ResultSet resultSet = statement.executeQuery()) {

                if (!resultSet.next()) {
                    throw new SQLException("Could not retrieve patient ID.");
                }

                generatedId = resultSet.getInt(1);
            }

            // Retrieve the newly inserted patient
            String selectSql = """
                    SELECT *
                    FROM patient
                    WHERE id = ?
                    """;

            try (PreparedStatement statement =
                         connection.prepareStatement(selectSql)) {

                statement.setInt(1, generatedId);

                try (ResultSet resultSet = statement.executeQuery()) {

                    if (resultSet.next()) {
                        return mapPatient(resultSet);
                    }
                }
            }
        }

        throw new SQLException(
                "Patient was inserted but could not be retrieved."
        );
    }


    // 2. Get a patient by ID
    public Patient getPatientById(int id) throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Patient ID must be positive."
            );
        }

        String sql = """
                SELECT *
                FROM patient
                WHERE id = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {
                    return mapPatient(resultSet);
                }
            }
        }

        return null;
    }


    // 3. Get all patients
    public List<Patient> getAllPatients() throws SQLException {

        String sql = """
                SELECT *
                FROM patient
                ORDER BY id
                """;

        List<Patient> patients = new ArrayList<>();

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {

                Patient patient = mapPatient(resultSet);

                patients.add(patient);
            }
        }

        return patients;
    }


    // 4. Update an existing patient
    public boolean updatePatient(Patient patient) throws SQLException {

        if (patient.getId() <= 0) {
            throw new IllegalArgumentException(
                    "Patient ID must be positive."
            );
        }

        String sql = """
                UPDATE patient
                SET
                    full_name = ?,
                    phone = ?,
                    address = ?,
                    date_of_birth = ?,
                    emergency_name = ?,
                    emergency_phone = ?,
                    allergies = ?
                WHERE id = ?
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, patient.getFullName());
            statement.setString(2, patient.getPhone());
            statement.setString(3, patient.getAddress());
            statement.setString(4, patient.getDateOfBirth().toString());
            statement.setString(5, patient.getEmergencyName());
            statement.setString(6, patient.getEmergencyPhone());
            statement.setString(7, patient.getAllergies());
            statement.setInt(8, patient.getId());

            int affectedRows = statement.executeUpdate();

            return affectedRows > 0;
        }
    }


    // 5. Deactivate a patient (Soft Delete)
    public boolean deactivatePatient(int id) throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Patient ID must be positive."
            );
        }

        String sql = """
                UPDATE patient
                SET is_active = 0
                WHERE id = ? AND is_active = 1
                """;

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            int affectedRows = statement.executeUpdate();

            return affectedRows > 0;
        }
    }


    // 6. Search patients by name or phone
    public List<Patient> searchPatients(String keyword) throws SQLException {

        if (keyword == null || keyword.isBlank()) {
            return new ArrayList<>();
        }

        String sql = """
                SELECT *
                FROM patient
                WHERE full_name LIKE ?
                   OR phone LIKE ?
                ORDER BY full_name
                """;

        List<Patient> patients = new ArrayList<>();

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            String searchPattern = "%" + keyword.trim() + "%";

            statement.setString(1, searchPattern);
            statement.setString(2, searchPattern);

            try (ResultSet resultSet = statement.executeQuery()) {

                while (resultSet.next()) {

                    Patient patient = mapPatient(resultSet);

                    patients.add(patient);
                }
            }
        }

        return patients;
    }


    // 7. Convert database row into Patient object
    private Patient mapPatient(ResultSet resultSet) throws SQLException {

        int id = resultSet.getInt("id");

        String fullName = resultSet.getString("full_name");
        String phone = resultSet.getString("phone");
        String address = resultSet.getString("address");

        LocalDate dateOfBirth =
                LocalDate.parse(resultSet.getString("date_of_birth"));

        String emergencyName = resultSet.getString("emergency_name");
        String emergencyPhone = resultSet.getString("emergency_phone");
        String allergies = resultSet.getString("allergies");

        boolean active = resultSet.getInt("is_active") == 1;

        LocalDateTime createdAt =
                Timestamp.valueOf(resultSet.getString("created_at"))
                        .toLocalDateTime();

        return new Patient(
                id,
                fullName,
                phone,
                address,
                dateOfBirth,
                emergencyName,
                emergencyPhone,
                allergies,
                active,
                createdAt
        );
    }

}
