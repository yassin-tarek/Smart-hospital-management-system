package com.careflow.service;

import com.careflow.dao.ActivityLogDao;
import com.careflow.dao.ReportDao;
import com.careflow.database.TransactionManager;
import com.careflow.exception.ValidationException;
import com.careflow.model.ActivityEntry;
import com.careflow.model.DailyCount;
import com.careflow.model.DailyRevenue;
import com.careflow.model.DashboardSummary;
import com.careflow.model.DepartmentBreakdown;
import com.careflow.model.enums.Permission;

import java.time.LocalDate;
import java.util.List;

/**
 * Provides dashboard KPIs (open to any logged-in user) and financial/operational
 * reports (protected by REPORT_VIEW). Knows nothing about JavaFX.
 */
public class ReportService {

    private final TransactionManager tx;
    private final ReportDao reportDao;
    private final ActivityLogDao activityLogDao;
    private final AccessControl access;

    public ReportService(TransactionManager tx,
                         ReportDao reportDao,
                         ActivityLogDao activityLogDao,
                         AccessControl access) {
        this.tx = tx;
        this.reportDao = reportDao;
        this.activityLogDao = activityLogDao;
        this.access = access;
    }

    public DashboardSummary dashboard(LocalDate date) {
        LocalDate target = date == null ? LocalDate.now() : date;
        return tx.read(conn -> reportDao.summary(conn, target));
    }

    public List<ActivityEntry> recentActivity(int limit) {
        int safeLimit = limit <= 0 ? 15 : Math.min(limit, 100);
        return tx.read(conn -> activityLogDao.findRecent(conn, safeLimit));
    }

    /** Chart preview for the dashboard (available to any logged-in user). */
    public List<DailyCount> dashboardAppointmentsPerDay(LocalDate from, LocalDate to) {
        validateRange(from, to);
        return tx.read(conn -> reportDao.appointmentsPerDay(conn, from, to));
    }

    public List<DailyRevenue> revenue(LocalDate from, LocalDate to) {
        access.require(Permission.REPORT_VIEW);
        validateRange(from, to);
        return tx.read(conn -> reportDao.revenueBetween(conn, from, to));
    }

    public long totalRevenue(LocalDate from, LocalDate to) {
        access.require(Permission.REPORT_VIEW);
        validateRange(from, to);
        return tx.read(conn -> reportDao.totalRevenueBetween(conn, from, to));
    }

    public long outstandingTotal() {
        access.require(Permission.REPORT_VIEW);
        return tx.read(reportDao::outstandingTotal);
    }

    public List<DailyCount> appointmentsPerDay(LocalDate from, LocalDate to) {
        access.require(Permission.REPORT_VIEW);
        validateRange(from, to);
        return tx.read(conn -> reportDao.appointmentsPerDay(conn, from, to));
    }

    public List<DepartmentBreakdown> departmentBreakdown(LocalDate from, LocalDate to) {
        access.require(Permission.REPORT_VIEW);
        validateRange(from, to);
        return tx.read(conn -> reportDao.departmentBreakdown(conn, from, to));
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new ValidationException("Select both a start date and an end date.");
        }
        if (from.isAfter(to)) {
            throw new ValidationException("Start date cannot be after end date.");
        }
    }
}
