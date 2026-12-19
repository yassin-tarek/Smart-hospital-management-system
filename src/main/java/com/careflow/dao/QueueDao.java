
package com.careflow.dao;

import com.careflow.model.QueueEntry;
import com.careflow.model.enums.Priority;
import com.careflow.model.enums.QueueStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class QueueDao {

    public record QueueDisplayRow(
            int queueEntryId,
            int appointmentId,
            int tokenNo,
            String patientName,
            String doctorName,
            String priority,
            String status,
            int missedCalls,
            String checkedInAt,
            String calledAt
    ) {}

    // 1. Get the next token number
    public int getNextTokenNumber(
            Connection connection,
            LocalDate date
    ) throws SQLException {

        String sql = """
                SELECT COALESCE(MAX(token_no), 0) + 1
                FROM queue_entry
                WHERE queue_date = ?
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, date.toString());

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getInt(1);
                }
            }
        }

        return 1;
    }

    // 2. Insert a queue entry
    public void insert(
            Connection connection,
            int appointmentId,
            LocalDate queueDate,
            int tokenNo,
            Priority priority,
            QueueStatus status
    ) throws SQLException {

        String sql = """
                INSERT INTO queue_entry
                (appointment_id, queue_date, token_no, priority,
                 status, missed_calls, checked_in_at)
                VALUES (?, ?, ?, ?, ?, 0, CURRENT_TIMESTAMP)
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, appointmentId);
            statement.setString(2, queueDate.toString());
            statement.setInt(3, tokenNo);
            statement.setString(4, priority.name());
            statement.setString(5, status.name());

            statement.executeUpdate();
        }
    }

    // 3. Find by ID
    public Optional<QueueEntry> findById(
            Connection connection,
            int id
    ) throws SQLException {

        String sql = """
                SELECT *
                FROM queue_entry
                WHERE id = ?
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return Optional.of(mapQueueEntry(result));
                }
            }
        }

        return Optional.empty();
    }

    // 4. Find by appointment ID
    public Optional<QueueEntry> findByAppointmentId(
            Connection connection,
            int appointmentId
    ) throws SQLException {

        String sql = """
                SELECT *
                FROM queue_entry
                WHERE appointment_id = ?
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, appointmentId);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return Optional.of(mapQueueEntry(result));
                }
            }
        }

        return Optional.empty();
    }

    // 5. Get queue entries for a date
    public List<QueueEntry> findByDate(
            Connection connection,
            LocalDate date
    ) throws SQLException {

        String sql = """
                SELECT *
                FROM queue_entry
                WHERE queue_date = ?
                ORDER BY token_no
                """;

        List<QueueEntry> entries = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, date.toString());

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    entries.add(mapQueueEntry(result));
                }
            }
        }

        return entries;
    }

    // 6. Find next waiting patient for a doctor
    public Optional<QueueEntry> findNextWaitingForDoctor(
            Connection connection,
            int doctorId,
            LocalDate date
    ) throws SQLException {

        String sql = """
                SELECT q.*
                FROM queue_entry q
                JOIN appointment a ON q.appointment_id = a.id
                WHERE a.doctor_id = ?
                  AND q.queue_date = ?
                  AND q.status = ?
                ORDER BY
                    CASE q.priority
                        WHEN 'URGENT' THEN 1
                        WHEN 'HIGH' THEN 2
                        ELSE 3
                    END,
                    q.checked_in_at,
                    q.token_no
                LIMIT 1
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, doctorId);
            statement.setString(2, date.toString());
            statement.setString(3, QueueStatus.WAITING.name());

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return Optional.of(mapQueueEntry(result));
                }
            }
        }

        return Optional.empty();
    }

    // 7. Update queue status
    public int updateStatus(
            Connection connection,
            int queueEntryId,
            QueueStatus expectedStatus,
            QueueStatus newStatus
    ) throws SQLException {

        String sql = """
                UPDATE queue_entry
                SET status = ?,
                    called_at = CASE
                        WHEN ? = 'CALLED'
                        THEN CURRENT_TIMESTAMP
                        ELSE called_at
                    END
                WHERE id = ?
                  AND status = ?
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, newStatus.name());
            statement.setString(2, newStatus.name());
            statement.setInt(3, queueEntryId);
            statement.setString(4, expectedStatus.name());

            return statement.executeUpdate();
        }
    }

    // 8. Skip patient and increment missed calls
    public int skipAndIncrementMissedCalls(
            Connection connection,
            int queueEntryId
    ) throws SQLException {

        String sql = """
                UPDATE queue_entry
                SET status = ?,
                    missed_calls = missed_calls + 1
                WHERE id = ?
                  AND status IN (?, ?)
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, QueueStatus.SKIPPED.name());
            statement.setInt(2, queueEntryId);
            statement.setString(3, QueueStatus.WAITING.name());
            statement.setString(4, QueueStatus.CALLED.name());

            return statement.executeUpdate();
        }
    }

    // 9. Get daily queue with patient and doctor names
    public List<QueueDisplayRow> findDailyQueueDetails(
            Connection connection,
            LocalDate queueDate
    ) throws SQLException {

        String sql = """
                SELECT
                    q.id AS queue_entry_id,
                    q.appointment_id,
                    q.token_no,
                    p.full_name AS patient_name,
                    u.full_name AS doctor_name,
                    q.priority,
                    q.status,
                    q.missed_calls,
                    q.checked_in_at,
                    q.called_at
                FROM queue_entry q
                JOIN appointment a ON q.appointment_id = a.id
                JOIN patient p ON a.patient_id = p.id
                JOIN doctor d ON a.doctor_id = d.id
                JOIN app_user u ON d.user_id = u.id
                WHERE q.queue_date = ?
                ORDER BY
                    CASE q.priority
                        WHEN 'URGENT' THEN 1
                        WHEN 'HIGH' THEN 2
                        ELSE 3
                    END,
                    q.checked_in_at,
                    q.token_no
                """;

        List<QueueDisplayRow> entries = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, queueDate.toString());

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    entries.add(new QueueDisplayRow(
                            result.getInt("queue_entry_id"),
                            result.getInt("appointment_id"),
                            result.getInt("token_no"),
                            result.getString("patient_name"),
                            result.getString("doctor_name"),
                            result.getString("priority"),
                            result.getString("status"),
                            result.getInt("missed_calls"),
                            result.getString("checked_in_at"),
                            result.getString("called_at")
                    ));
                }
            }
        }

        return entries;
    }

    // 10. Map database row to QueueEntry
    private QueueEntry mapQueueEntry(ResultSet result)
            throws SQLException {

        String calledAtValue = result.getString("called_at");

        LocalDateTime calledAt = calledAtValue == null
                ? null
                : LocalDateTime.parse(calledAtValue.replace(" ", "T"));

        return new QueueEntry(
                result.getInt("id"),
                result.getInt("appointment_id"),
                LocalDate.parse(result.getString("queue_date")),
                result.getInt("token_no"),
                result.getString("priority"),
                result.getString("status"),
                result.getInt("missed_calls"),
                LocalDateTime.parse(
                        result.getString("checked_in_at").replace(" ", "T")),
                calledAt
        );
    }
}
