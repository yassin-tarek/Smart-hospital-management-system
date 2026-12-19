package com.careflow.service;

import com.careflow.Check;
import com.careflow.TestCase;
import com.careflow.TestDatabase;
import com.careflow.dao.jdbc.JdbcActivityLogDao;
import com.careflow.dao.jdbc.JdbcReportDao;
import com.careflow.exception.UnauthorizedException;
import com.careflow.exception.ValidationException;
import com.careflow.model.DashboardSummary;
import com.careflow.model.DepartmentBreakdown;
import com.careflow.model.User;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

/**
 * Phase 8 verification:
 * - Dashboard KPIs and report totals match seeded SQLite database exactly.
 * - Date range validation rejects inverted ranges.
 * - RBAC blocks users without REPORT_VIEW from financial reports.
 */
public class ReportServiceTest implements TestCase {

    @Override
    public String name() {
        return "ReportService (Phase 8)";
    }

    @Override
    public void run() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            Session session = new Session();
            session.start(new User(1, "admin", "h", "s", "Admin User",
                    Role.ADMIN, true, LocalDateTime.now()),
                    EnumSet.of(Permission.ADMIN_MANAGE, Permission.REPORT_VIEW));
            AccessControl access = new AccessControl(session);

            ReportService reports = new ReportService(
                    db.tx(), new JdbcReportDao(), new JdbcActivityLogDao(), access);

            // Seeded data has 3 active patients, 1 low-stock med (Omeprazole qty 0 <= reorder 15),
            // 2 appointments on 2026-12-16 (1 completed, 0 cancelled),
            // 1 payment of 40000 piasters on current date (DEFAULT CURRENT_TIMESTAMP),
            // 1 outstanding invoice with remaining 46000 piasters.
            DashboardSummary seedDay = reports.dashboard(LocalDate.of(2026, 12, 16));
            Check.equalTo(3, seedDay.getPatients(), "3 seeded active patients");
            Check.equalTo(2, seedDay.getAppointmentsToday(), "2 seeded appointments on 2026-12-16");
            Check.equalTo(1, seedDay.getCompleted(), "1 completed appointment on 2026-12-16");
            Check.equalTo(1, seedDay.getLowStock(), "1 low-stock medication (Omeprazole)");

            Check.equalTo(46000L, reports.outstandingTotal(),
                    "Outstanding total must match seed invoice balance (46000 piasters)");

            LocalDate today = LocalDate.now();
            Check.equalTo(40000L, reports.totalRevenue(today.minusDays(1), today.plusDays(1)),
                    "Revenue total must match seeded payment (40000 piasters)");

            List<DepartmentBreakdown> depts = reports.departmentBreakdown(
                    LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
            Check.isTrue(depts.size() == 7, "All 7 active departments must appear in breakdown");
            Check.equalTo("Cardiology", depts.get(0).departmentName(),
                    "Cardiology has the completed paid visit and should lead breakdown");

            Check.expectThrows(ValidationException.class,
                    () -> reports.revenue(today, today.minusDays(5)),
                    "Inverted date range must be rejected");

            // Doctor does not hold REPORT_VIEW
            session.start(new User(3, "ahmed", "h", "s", "Dr. Ahmed",
                    Role.DOCTOR, true, LocalDateTime.now()),
                    EnumSet.of(Permission.CONSULTATION_MANAGE));
            Check.expectThrows(UnauthorizedException.class,
                    () -> reports.revenue(today.minusDays(7), today),
                    "Doctor must not access financial reports");
            Check.expectThrows(UnauthorizedException.class,
                    reports::outstandingTotal,
                    "Doctor must not view outstanding total");
        }
    }
}
