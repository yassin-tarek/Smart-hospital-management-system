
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
import java.util.Optional;

public class QueueDao {

    // 1. Get the next token number for a specific date
    public int getNextTokenNumber(
            Connection connection,
            LocalDate date
    ) throws SQLException {

        String sql = """
                SELECT COALESCE(MAX(token_no), 0) + 1
                FROM queue_entry
                WHERE queue_date = ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, date.toString());

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getInt(1);
                }
            }
        }

        return 1;
    }

    // 2. Insert a new queue entry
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

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, appointmentId);
            statement.setString(2, queueDate.toString());
            statement.setInt(3, tokenNo);
            statement.setString(4, priority.name());
            statement.setString(5, status.name());

            statement.executeUpdate();
        }
    }

    // 3. Find a queue entry by ID
    public Optional<QueueEntry> findById(
            Connection connection,
            int id
    ) throws SQLException {

        String sql = """
                SELECT *
                FROM queue_entry
                WHERE id = ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            try (ResultSet result = statement.executeQuery()) {

                if (result.next()) {
                    return Optional.of(mapQueueEntry(result));
                }
            }
        }

        return Optional.empty();
    }

    // 4. Convert database row into QueueEntry
    private QueueEntry mapQueueEntry(ResultSet result)
            throws SQLException {

        String calledAtValue = result.getString("called_at");

        LocalDateTime calledAt = calledAtValue == null
                ? null
                : LocalDateTime.parse(
                        calledAtValue.replace(" ", "T"));

        return new QueueEntry(
                result.getInt("id"),
                result.getInt("appointment_id"),
                LocalDate.parse(result.getString("queue_date")),
                result.getInt("token_no"),
                result.getString("priority"),
                result.getString("status"),
                result.getInt("missed_calls"),
                LocalDateTime.parse(
                        result.getString("checked_in_at")
                                .replace(" ", "T")),
                calledAt
        );
    }
}
