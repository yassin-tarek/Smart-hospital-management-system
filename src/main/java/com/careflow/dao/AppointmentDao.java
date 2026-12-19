package com.careflow.dao;

import com.careflow.model.Appointment;
import com.careflow.model.enums.AppointmentStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Appointments.
 *
 * Every method takes the Connection from the caller, so the overlap check
 * and the insert can run in the same transaction (see TransactionManager).
 *
 * Times are stored as text like 2026-12-16T09:00. One fixed format makes the
 * text comparisons in the SQL below behave like real time comparisons.
 */
public class AppointmentDao {

    private static final DateTimeFormatter DB_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

    private static final String SELECT_APPOINTMENT =
            "SELECT id, patient_id, doctor_id, start_at, end_at, status, "
                    + "is_walk_in, reason, created_by FROM appointment ";

    // Appointments that still hold their slot
    private static final String ACTIVE =
            "status NOT IN ('CANCELLED','NO_SHOW') ";

    // 1. Add an appointment and return its new ID
    public int insert(Connection connection, Appointment appointment)
            throws SQLException {

        String sql = "INSERT INTO appointment "
                + "(patient_id, doctor_id, start_at, end_at, status, "
                + "is_walk_in, reason, created_by) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, appointment.getPatientId());
            statement.setInt(2, appointment.getDoctorId());
            statement.setString(3, format(appointment.getStartAt()));
            statement.setString(4, format(appointment.getEndAt()));
            statement.setString(5, appointment.getStatus().name());
            statement.setInt(6, appointment.isWalkIn() ? 1 : 0);
            statement.setString(7, appointment.getReason());
            statement.setInt(8, appointment.getCreatedBy());
            statement.executeUpdate();
        }

        try (PreparedStatement statement =
                     connection.prepareStatement("SELECT last_insert_rowid()");
             ResultSet resultSet = statement.executeQuery()) {

            if (!resultSet.next()) {
                throw new SQLException("Could not retrieve appointment ID.");
            }
            return resultSet.getInt(1);
        }
    }

    // 2. Get one appointment
    public Optional<Appointment> findById(Connection connection, int id)
            throws SQLException {

        try (PreparedStatement statement = connection.prepareStatement(
                SELECT_APPOINTMENT + "WHERE id = ?")) {

            statement.setInt(1, id);
            return readAll(statement).stream().findFirst();
        }
    }

    // 3. Booked appointments of a doctor that share time with [start, end).
    // Walk-ins are ignored because they do not occupy a booked slot.
    // excludeId lets a reschedule ignore the appointment being moved (use 0 for none).
    public List<Appointment> findOverlapping(
            Connection connection, int doctorId,
            LocalDateTime start, LocalDateTime end, int excludeId)
            throws SQLException {

        String sql = SELECT_APPOINTMENT
                + "WHERE doctor_id = ? AND is_walk_in = 0 AND " + ACTIVE
                + "AND start_at < ? AND end_at > ? AND id <> ? "
                + "ORDER BY start_at";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, doctorId);
            statement.setString(2, format(end));
            statement.setString(3, format(start));
            statement.setInt(4, excludeId);
            return readAll(statement);
        }
    }

    // 4. The same check for a patient, so one person cannot be in two places
    public List<Appointment> findOverlappingForPatient(
            Connection connection, int patientId,
            LocalDateTime start, LocalDateTime end, int excludeId)
            throws SQLException {

        String sql = SELECT_APPOINTMENT
                + "WHERE patient_id = ? AND is_walk_in = 0 AND " + ACTIVE
                + "AND start_at < ? AND end_at > ? AND id <> ? "
                + "ORDER BY start_at";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, patientId);
            statement.setString(2, format(end));
            statement.setString(3, format(start));
            statement.setInt(4, excludeId);
            return readAll(statement);
        }
    }

    // 5. Every appointment starting in [from, to), for the day or week view
    public List<Appointment> findBetween(
            Connection connection, LocalDateTime from, LocalDateTime to)
            throws SQLException {

        String sql = SELECT_APPOINTMENT
                + "WHERE start_at >= ? AND start_at < ? ORDER BY start_at";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, format(from));
            statement.setString(2, format(to));
            return readAll(statement);
        }
    }

    // 6. The same for one doctor
    public List<Appointment> findByDoctorBetween(
            Connection connection, int doctorId,
            LocalDateTime from, LocalDateTime to) throws SQLException {

        String sql = SELECT_APPOINTMENT
                + "WHERE doctor_id = ? AND start_at >= ? AND start_at < ? "
                + "ORDER BY start_at";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, doctorId);
            statement.setString(2, format(from));
            statement.setString(3, format(to));
            return readAll(statement);
        }
    }

    // 7. A patient's appointments, newest first
    public List<Appointment> findByPatient(Connection connection, int patientId)
            throws SQLException {

        try (PreparedStatement statement = connection.prepareStatement(
                SELECT_APPOINTMENT
                        + "WHERE patient_id = ? ORDER BY start_at DESC")) {

            statement.setInt(1, patientId);
            return readAll(statement);
        }
    }

    // 8. Change the status only if it is still what the caller saw.
    // Returns 0 when someone else changed it first (for example a cancel and a
    // check-in at the same moment), so the caller can refuse instead of overwriting.
    public int updateStatus(
            Connection connection, int id,
            AppointmentStatus expected, AppointmentStatus next)
            throws SQLException {

        String sql = "UPDATE appointment SET status = ? "
                + "WHERE id = ? AND status = ?";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, next.name());
            statement.setInt(2, id);
            statement.setString(3, expected.name());
            return statement.executeUpdate();
        }
    }

    // 9. Move a BOOKED appointment to a new time (0 rows = no longer BOOKED)
    public int reschedule(
            Connection connection, int id,
            LocalDateTime start, LocalDateTime end) throws SQLException {

        String sql = "UPDATE appointment SET start_at = ?, end_at = ? "
                + "WHERE id = ? AND status = 'BOOKED'";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, format(start));
            statement.setString(2, format(end));
            statement.setInt(3, id);
            return statement.executeUpdate();
        }
    }

    // ---------- helpers ----------

    private static String format(LocalDateTime time) {
        return time.format(DB_FORMAT);
    }

    private List<Appointment> readAll(PreparedStatement statement)
            throws SQLException {

        List<Appointment> appointments = new ArrayList<>();

        try (ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                appointments.add(mapAppointment(resultSet));
            }
        }
        return appointments;
    }

    private Appointment mapAppointment(ResultSet resultSet)
            throws SQLException {

        return new Appointment(
                resultSet.getInt("id"),
                resultSet.getInt("patient_id"),
                resultSet.getInt("doctor_id"),
                LocalDateTime.parse(resultSet.getString("start_at")),
                LocalDateTime.parse(resultSet.getString("end_at")),
                AppointmentStatus.valueOf(resultSet.getString("status")),
                resultSet.getInt("is_walk_in") == 1,
                resultSet.getString("reason"),
                resultSet.getInt("created_by"));
    }
}
