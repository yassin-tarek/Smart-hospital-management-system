package com.careflow.service;

import com.careflow.Check;
import com.careflow.TestCase;
import com.careflow.database.DatabaseConnection;
import com.careflow.database.DatabaseInitializer;
import com.careflow.database.TransactionManager;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.ValidationException;
import com.careflow.model.DoctorSchedule;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Tests working periods and DoctorService.getSchedule / setSchedule.
 * Uses a temporary database built from schema.sql and seed.sql, so the real
 * data is never touched. The seed gives doctor 1 one period:
 * Wednesday 09:00-15:00.
 */
public class DoctorScheduleTest implements TestCase {

    // 2026-12-16 is a Wednesday.
    private static final LocalDateTime WED_0900 = LocalDateTime.of(2026, 12, 16, 9, 0);

    @Override
    public String name() {
        return "DoctorSchedule";
    }

    @Override
    public void run() throws Exception {

        Path file = Files.createTempFile("careflow-schedule-", ".db");
        String previous = System.getProperty(DatabaseConnection.URL_PROPERTY);
        System.setProperty(DatabaseConnection.URL_PROPERTY,
                "jdbc:sqlite:" + file.toAbsolutePath());

        try {
            DatabaseInitializer.initialize();
            DoctorService service = new DoctorService(new TransactionManager());

            coversInsideAndOnTheBoundary();
            coversRejectsOutsideTimes();
            invalidPeriodIsRejected();
            seededScheduleIsReadable(service);
            overlappingPeriodsAreRejectedAndNothingChanges(service);
            unknownDoctorIsRejected(service);
            setScheduleReplacesEverything(service);
            emptyListClearsSchedule(service);

        } finally {
            if (previous == null) {
                System.clearProperty(DatabaseConnection.URL_PROPERTY);
            } else {
                System.setProperty(DatabaseConnection.URL_PROPERTY, previous);
            }
            deleteQuietly(file);
            deleteQuietly(Path.of(file + "-wal"));
            deleteQuietly(Path.of(file + "-shm"));
        }
    }

    // ---------- model ----------

    private void coversInsideAndOnTheBoundary() {
        DoctorSchedule period = wednesday(1, 9, 15);

        Check.isTrue(period.covers(WED_0900, WED_0900.plusMinutes(30)),
                "A visit starting exactly at opening time is allowed");
        Check.isTrue(period.covers(at(14, 30), at(15, 0)),
                "A visit ending exactly at closing time is allowed");
        Check.isTrue(period.covers(at(9, 0), at(15, 0)),
                "A visit filling the whole period is allowed");
    }

    private void coversRejectsOutsideTimes() {
        DoctorSchedule period = wednesday(1, 9, 15);

        Check.isFalse(period.covers(at(8, 30), at(9, 0)),
                "A visit before opening is outside the period");
        Check.isFalse(period.covers(at(14, 45), at(15, 15)),
                "A visit running past closing is outside the period");
        Check.isFalse(period.covers(at(15, 0), at(15, 30)),
                "A visit starting at closing time is outside the period");
        Check.isFalse(period.covers(
                        WED_0900.plusDays(1), WED_0900.plusDays(1).plusMinutes(30)),
                "A Thursday visit is outside a Wednesday period");
        Check.isFalse(period.covers(at(10, 0), at(9, 0)),
                "A visit that ends before it starts is invalid");
        Check.isFalse(period.covers(at(14, 0), at(16, 0).plusDays(1)),
                "A visit spanning two days is not covered");
    }

    private void invalidPeriodIsRejected() {
        Check.expectThrows(IllegalArgumentException.class,
                () -> new DoctorSchedule(1, DayOfWeek.MONDAY,
                        LocalTime.of(12, 0), LocalTime.of(9, 0)),
                "End before start must be rejected");
        Check.expectThrows(IllegalArgumentException.class,
                () -> new DoctorSchedule(1, DayOfWeek.MONDAY,
                        LocalTime.of(9, 0), LocalTime.of(9, 0)),
                "Zero-length period must be rejected");
        Check.expectThrows(IllegalArgumentException.class,
                () -> new DoctorSchedule(0, DayOfWeek.MONDAY,
                        LocalTime.of(9, 0), LocalTime.of(10, 0)),
                "Doctor id 0 must be rejected");
    }

    // ---------- service and database ----------

    private void seededScheduleIsReadable(DoctorService service) {
        List<DoctorSchedule> periods = service.getSchedule(1);

        Check.equalTo(1, periods.size(), "Seed gives doctor 1 one period");
        Check.equalTo(DayOfWeek.WEDNESDAY, periods.get(0).getDayOfWeek(), "Day");
        Check.equalTo(LocalTime.of(9, 0), periods.get(0).getStartTime(), "Start");
        Check.equalTo(LocalTime.of(15, 0), periods.get(0).getEndTime(), "End");
    }

    private void overlappingPeriodsAreRejectedAndNothingChanges(
            DoctorService service) throws Exception {

        Check.expectThrows(ValidationException.class,
                () -> service.setSchedule(1, List.of(
                        monday(1, 8, 12), monday(1, 11, 14))),
                "Overlapping periods on one day must be rejected");

        Check.equalTo(1, service.getSchedule(1).size(),
                "A rejected change must keep the old schedule");

        // Touching periods are fine: 08-12 and 12-14 share no time.
        service.setSchedule(1, List.of(monday(1, 8, 12), monday(1, 12, 14)));
        Check.equalTo(2, service.getSchedule(1).size(),
                "Back-to-back periods are allowed");
    }

    private void unknownDoctorIsRejected(DoctorService service) {
        Check.expectThrows(BusinessRuleException.class,
                () -> service.setSchedule(9999, List.of(monday(9999, 8, 12))),
                "Unknown doctor must be rejected");

        Check.expectThrows(ValidationException.class,
                () -> service.setSchedule(1, List.of(monday(2, 8, 12))),
                "A period for another doctor must be rejected");
    }

    private void setScheduleReplacesEverything(DoctorService service) throws Exception {
        List<DoctorSchedule> saved = service.setSchedule(1, List.of(
                monday(1, 8, 12), friday(1, 10, 14)));

        Check.equalTo(2, saved.size(), "Two periods saved");
        Check.equalTo(DayOfWeek.MONDAY, saved.get(0).getDayOfWeek(),
                "Results come back in week order");
        Check.equalTo(DayOfWeek.FRIDAY, saved.get(1).getDayOfWeek(), "Friday second");

        Check.equalTo(0, (int) service.getSchedule(1).stream()
                        .filter(p -> p.getDayOfWeek() == DayOfWeek.WEDNESDAY).count(),
                "The old Wednesday period is gone");

        Check.equalTo(1, service.getSchedule(2).size(),
                "Another doctor's schedule is untouched");
    }

    private void emptyListClearsSchedule(DoctorService service) throws Exception {
        service.setSchedule(1, List.of());
        Check.equalTo(0, service.getSchedule(1).size(), "Schedule cleared");
    }

    // ---------- helpers ----------

    private DoctorSchedule wednesday(int doctorId, int fromHour, int toHour) {
        return period(doctorId, DayOfWeek.WEDNESDAY, fromHour, toHour);
    }

    private DoctorSchedule monday(int doctorId, int fromHour, int toHour) {
        return period(doctorId, DayOfWeek.MONDAY, fromHour, toHour);
    }

    private DoctorSchedule friday(int doctorId, int fromHour, int toHour) {
        return period(doctorId, DayOfWeek.FRIDAY, fromHour, toHour);
    }

    private DoctorSchedule period(int doctorId, DayOfWeek day, int from, int to) {
        return new DoctorSchedule(doctorId, day,
                LocalTime.of(from, 0), LocalTime.of(to, 0));
    }

    private LocalDateTime at(int hour, int minute) {
        return WED_0900.withHour(hour).withMinute(minute);
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // A leftover temp file is harmless.
        }
    }
}
