
package com.careflow.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

public class QueueDao {

    public int getNextTokenNumber(Connection connection, LocalDate date)
            throws SQLException {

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
}
