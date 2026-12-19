package com.careflow.dao;

import com.careflow.model.DailyCount;
import com.careflow.model.DailyRevenue;
import com.careflow.model.DashboardSummary;
import com.careflow.model.DepartmentBreakdown;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/** Read-only statistics DAO (deliberately does not extend Dao&lt;T&gt; — ISP). */
public interface ReportDao {
    DashboardSummary summary(Connection connection, LocalDate date) throws SQLException;
    List<DailyRevenue> revenueBetween(Connection connection, LocalDate from, LocalDate to) throws SQLException;
    long totalRevenueBetween(Connection connection, LocalDate from, LocalDate to) throws SQLException;
    long outstandingTotal(Connection connection) throws SQLException;
    List<DailyCount> appointmentsPerDay(Connection connection, LocalDate from, LocalDate to) throws SQLException;
    List<DepartmentBreakdown> departmentBreakdown(Connection connection, LocalDate from, LocalDate to) throws SQLException;
}
