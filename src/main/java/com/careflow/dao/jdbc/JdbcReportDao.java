package com.careflow.dao.jdbc;

import com.careflow.dao.ReportDao;
import com.careflow.model.DailyCount;
import com.careflow.model.DailyRevenue;
import com.careflow.model.DashboardSummary;
import com.careflow.model.DepartmentBreakdown;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Read-only JDBC queries using aggregate SQL (COUNT, SUM, GROUP BY). */
public class JdbcReportDao implements ReportDao {

    @Override
    public DashboardSummary summary(Connection connection, LocalDate date) throws SQLException {
        String day = date.toString();
        String dayPrefix = day + "%";

        int patients = queryInt(connection,
                "SELECT COUNT(*) FROM patient WHERE is_active = 1");
        int appointmentsToday = queryInt(connection,
                "SELECT COUNT(*) FROM appointment WHERE start_at LIKE ?", dayPrefix);
        int waiting = queryInt(connection,
                "SELECT COUNT(*) FROM queue_entry WHERE queue_date = ? AND status IN ('WAITING', 'CALLED', 'SKIPPED')",
                day);
        int completed = queryInt(connection,
                "SELECT COUNT(*) FROM appointment WHERE start_at LIKE ? AND status = 'COMPLETED'",
                dayPrefix);
        int cancelled = queryInt(connection,
                "SELECT COUNT(*) FROM appointment WHERE start_at LIKE ? AND status IN ('CANCELLED', 'NO_SHOW')",
                dayPrefix);
        long revenue = queryLong(connection,
                "SELECT COALESCE(SUM(amount), 0) FROM payment WHERE substr(paid_at, 1, 10) = ?",
                day);
        int lowStock = queryInt(connection,
                "SELECT COUNT(*) FROM medication WHERE is_active = 1 AND stock_qty <= reorder_level");

        return new DashboardSummary(
                patients, appointmentsToday, waiting, completed, cancelled, revenue, lowStock);
    }

    @Override
    public List<DailyRevenue> revenueBetween(Connection connection, LocalDate from, LocalDate to)
            throws SQLException {
        String sql = """
                SELECT substr(paid_at, 1, 10) AS day,
                       COALESCE(SUM(amount), 0) AS total
                FROM payment
                WHERE substr(paid_at, 1, 10) BETWEEN ? AND ?
                GROUP BY substr(paid_at, 1, 10)
                ORDER BY day ASC
                """;
        List<DailyRevenue> rows = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, from.toString());
            ps.setString(2, to.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new DailyRevenue(rs.getString("day"), rs.getLong("total")));
                }
            }
        }
        return rows;
    }

    @Override
    public long totalRevenueBetween(Connection connection, LocalDate from, LocalDate to)
            throws SQLException {
        return queryLong(connection,
                "SELECT COALESCE(SUM(amount), 0) FROM payment WHERE substr(paid_at, 1, 10) BETWEEN ? AND ?",
                from.toString(), to.toString());
    }

    @Override
    public long outstandingTotal(Connection connection) throws SQLException {
        return queryLong(connection,
                "SELECT COALESCE(SUM(remaining), 0) FROM invoice_balance WHERE remaining > 0");
    }

    @Override
    public List<DailyCount> appointmentsPerDay(Connection connection, LocalDate from, LocalDate to)
            throws SQLException {
        String sql = """
                SELECT substr(start_at, 1, 10) AS day,
                       COUNT(*) AS cnt
                FROM appointment
                WHERE substr(start_at, 1, 10) BETWEEN ? AND ?
                GROUP BY substr(start_at, 1, 10)
                ORDER BY day ASC
                """;
        List<DailyCount> rows = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, from.toString());
            ps.setString(2, to.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new DailyCount(rs.getString("day"), rs.getInt("cnt")));
                }
            }
        }
        return rows;
    }

    @Override
    public List<DepartmentBreakdown> departmentBreakdown(
            Connection connection, LocalDate from, LocalDate to) throws SQLException {
        String sql = """
                SELECT dept.name AS dept_name,
                       COUNT(DISTINCT a.id) AS appt_count,
                       COALESCE(SUM(p.amount), 0) AS revenue
                FROM department dept
                LEFT JOIN doctor d ON d.department_id = dept.id
                LEFT JOIN appointment a
                       ON a.doctor_id = d.id
                      AND substr(a.start_at, 1, 10) BETWEEN ? AND ?
                LEFT JOIN invoice i ON i.appointment_id = a.id
                LEFT JOIN payment p ON p.invoice_id = i.id
                WHERE dept.is_active = 1
                GROUP BY dept.id, dept.name
                ORDER BY revenue DESC, appt_count DESC, dept.name ASC
                """;
        List<DepartmentBreakdown> rows = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, from.toString());
            ps.setString(2, to.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new DepartmentBreakdown(
                            rs.getString("dept_name"),
                            rs.getInt("appt_count"),
                            rs.getLong("revenue")
                    ));
                }
            }
        }
        return rows;
    }

    private static int queryInt(Connection connection, String sql, Object... params)
            throws SQLException {
        return (int) queryLong(connection, sql, params);
    }

    private static long queryLong(Connection connection, String sql, Object... params)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }
}
