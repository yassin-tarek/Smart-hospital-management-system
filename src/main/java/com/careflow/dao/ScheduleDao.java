package com.careflow.dao;

import com.careflow.model.DoctorSchedule;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Working periods of doctors.
 *
 * Every method takes the Connection from the caller, so several DAOs can
 * share one transaction (see TransactionManager).
 */
public class ScheduleDao {

    private static final String SELECT_SCHEDULE =
            "SELECT id, doctor_id, day_of_week, start_time, end_time "
                    + "FROM doctor_schedule ";

    // 1. All periods of one doctor, in week order
    public List<DoctorSchedule> findByDoctor(
            Connection connection, int doctorId) throws SQLException {

        String sql = SELECT_SCHEDULE
                + "WHERE doctor_id = ? "
                + "ORDER BY day_of_week, start_time";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, doctorId);
            return readAll(statement);
        }
    }

    // 2. The periods of one doctor on one weekday
    public List<DoctorSchedule> findByDoctorAndDay(
            Connection connection, int doctorId, DayOfWeek day)
            throws SQLException {

        String sql = SELECT_SCHEDULE
                + "WHERE doctor_id = ? AND day_of_week = ? "
                + "ORDER BY start_time";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, doctorId);
            statement.setInt(2, day.getValue());
            return readAll(statement);
        }
    }

    // 3. Add one period and return its new ID
    public int insert(Connection connection, DoctorSchedule schedule)
            throws SQLException {

        String sql = "INSERT INTO doctor_schedule "
                + "(doctor_id, day_of_week, start_time, end_time) "
                + "VALUES (?, ?, ?, ?)";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, schedule.getDoctorId());
            statement.setInt(2, schedule.getDayOfWeek().getValue());
            statement.setString(3, schedule.getStartTime().toString());
            statement.setString(4, schedule.getEndTime().toString());
            statement.executeUpdate();
        }

        try (PreparedStatement statement =
                     connection.prepareStatement("SELECT last_insert_rowid()");
             ResultSet resultSet = statement.executeQuery()) {

            if (!resultSet.next()) {
                throw new SQLException("Could not retrieve schedule ID.");
            }
            return resultSet.getInt(1);
        }
    }

    // 4. Remove every period of one doctor (returns how many were removed)
    public int deleteByDoctor(Connection connection, int doctorId)
            throws SQLException {

        String sql = "DELETE FROM doctor_schedule WHERE doctor_id = ?";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, doctorId);
            return statement.executeUpdate();
        }
    }

    private List<DoctorSchedule> readAll(PreparedStatement statement)
            throws SQLException {

        List<DoctorSchedule> periods = new ArrayList<>();

        try (ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                periods.add(mapSchedule(resultSet));
            }
        }
        return periods;
    }

    private DoctorSchedule mapSchedule(ResultSet resultSet)
            throws SQLException {

        return new DoctorSchedule(
                resultSet.getInt("id"),
                resultSet.getInt("doctor_id"),
                DayOfWeek.of(resultSet.getInt("day_of_week")),
                LocalTime.parse(resultSet.getString("start_time")),
                LocalTime.parse(resultSet.getString("end_time")));
    }
}
