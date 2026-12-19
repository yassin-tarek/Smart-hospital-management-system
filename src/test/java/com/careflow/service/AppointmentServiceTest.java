package com.careflow.service;

import com.careflow.Check;
import com.careflow.TestCase;
import com.careflow.dao.AppointmentDao;
import com.careflow.dao.DoctorDao;
import com.careflow.dao.PatientDao;
import com.careflow.dao.ScheduleDao;
import com.careflow.database.DatabaseConnection;
import com.careflow.database.DatabaseInitializer;
import com.careflow.database.TransactionManager;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.UnauthorizedException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Appointment;
import com.careflow.model.TimeSlot;
import com.careflow.model.User;
import com.careflow.model.enums.AppointmentStatus;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;
import com.careflow.service.impl.AppointmentServiceImpl;
import com.careflow.service.proxy.AppointmentServiceProxy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Booking rules and scenario 2 (double booking).
 *
 * Uses a temporary database built from schema.sql and seed.sql.
 * Seed: patients 1-3, doctor 1 (Cardiology, 30 min, Wednesday 09:00-15:00),
 * doctor 2 (Pediatrics, 20 min, Wednesday 10:00-16:00).
 * The clock is fixed at Saturday 2026-12-19 08:00; the tests book on
 * Wednesday 2026-12-23.
 */
public class AppointmentServiceTest implements TestCase {

    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final LocalDate DAY = LocalDate.of(2026, 12, 23); // Wednesday

    private final AppointmentDao appointmentDao = new AppointmentDao();
    private TransactionManager tm;
    private Session receptionist;
    private AppointmentService service;

    @Override
    public String name() {
        return "AppointmentService";
    }

    @Override
    public void run() throws Exception {

        Path file = Files.createTempFile("careflow-appt-", ".db");
        String previous = System.getProperty(DatabaseConnection.URL_PROPERTY);
        System.setProperty(DatabaseConnection.URL_PROPERTY,
                "jdbc:sqlite:" + file.toAbsolutePath());

        try {
            DatabaseInitializer.initialize();

            tm = new TransactionManager();
            receptionist = sessionFor(Role.RECEPTIONIST,
                    EnumSet.of(Permission.APPOINTMENT_MANAGE));
            service = serviceAt(tm, receptionist,
                    LocalDateTime.of(2026, 12, 19, 8, 0));

            slotsComeFromTheSchedule();
            bookingTakesTheSlot();
            sameOrOverlappingSlotIsRefused();
            workingHoursBoundaries();
            invalidInputIsRefused();
            patientCannotBeInTwoPlaces();
            cancelFreesTheSlot();
            rescheduleRules();
            noShowRules();
            bookInDepartment();
            proxyChecksPermissions();
            twoUsersOneSlot();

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

    // ---------- tests ----------

    private void slotsComeFromTheSchedule() {
        List<TimeSlot> doctor1 = service.availableSlots(1, DAY);
        Check.equalTo(12, doctor1.size(), "09:00-15:00 in 30 minute slots");
        Check.equalTo(at(9, 0), doctor1.get(0).getStart(), "First slot");
        Check.equalTo(at(14, 30), doctor1.get(11).getStart(), "Last slot");
        Check.equalTo(0, occupied(doctor1), "Nothing is booked yet");

        Check.equalTo(18, service.availableSlots(2, DAY).size(),
                "10:00-16:00 in 20 minute slots");
        Check.equalTo(0, service.availableSlots(1, DAY.plusDays(1)).size(),
                "Doctor 1 does not work on Thursday");
        Check.equalTo(0, service.availableSlots(1, LocalDate.of(2026, 12, 16)).size(),
                "Slots in the past are left out");
    }

    private void bookingTakesTheSlot() {
        Appointment booked = service.book(1, 1, at(9, 0), "  check-up ");

        Check.isTrue(booked.getId() > 0, "Saved appointment has an id");
        Check.equalTo(AppointmentStatus.BOOKED, booked.getStatus(), "Starts as BOOKED");
        Check.equalTo(at(9, 30), booked.getEndAt(), "End = start + slot length");
        Check.equalTo("check-up", booked.getReason(), "Reason is trimmed");
        Check.equalTo(2, booked.getCreatedBy(), "Created by the logged-in user");

        List<TimeSlot> slots = service.availableSlots(1, DAY);
        Check.equalTo(1, occupied(slots), "One slot is now taken");
        Check.isTrue(slots.get(0).isOccupied(), "It is the 09:00 slot");
    }

    private void sameOrOverlappingSlotIsRefused() {
        refused("taken", () -> service.book(2, 1, at(9, 0), null));
        refused("every 30 minutes", () -> service.book(2, 1, at(9, 15), null));
        Check.equalTo(1, service.findByDoctorBetween(
                1, DAY.atStartOfDay(), DAY.plusDays(1).atStartOfDay()).size(),
                "Refused bookings leave nothing behind");
    }

    private void workingHoursBoundaries() {
        Appointment last = service.book(1, 1, at(14, 30), null); // ends exactly at 15:00
        Check.equalTo(at(15, 0), last.getEndAt(), "Last slot ends at closing time");

        refused("does not work", () -> service.book(2, 1, at(15, 0), null));
        refused("does not work", () -> service.book(2, 1, at(8, 30), null));
        refused("does not work",
                () -> service.book(2, 1, DAY.plusDays(1).atTime(9, 0), null));
        refused("every 30 minutes", () -> service.book(2, 1, at(10, 10), null));
    }

    private void invalidInputIsRefused() {
        refused("past", () -> service.book(2, 1,
                LocalDateTime.of(2026, 12, 18, 9, 0), null));
        Check.expectThrows(ValidationException.class,
                () -> service.book(2, 1, null, null), "Time is required");
        Check.expectThrows(ValidationException.class,
                () -> service.book(0, 1, at(10, 0), null), "Patient is required");
        Check.expectThrows(ValidationException.class,
                () -> service.book(2, 0, at(10, 0), null), "Doctor is required");
        refused("not found", () -> service.book(999, 1, at(10, 0), null));
        refused("not found", () -> service.book(2, 999, at(10, 0), null));
    }

    private void patientCannotBeInTwoPlaces() {
        service.book(3, 1, at(11, 0), null);
        refused("already has", () -> service.book(3, 2, at(11, 0), null));
    }

    private void cancelFreesTheSlot() {
        Appointment first = service.book(2, 1, at(12, 0), null);
        service.cancel(first.getId());
        Check.equalTo(AppointmentStatus.CANCELLED, statusOf(first.getId()),
                "Cancelled");

        Appointment second = service.book(3, 1, at(12, 0), null);
        Check.isTrue(second.getId() != first.getId(),
                "A cancelled slot can be booked again");

        refused("cannot become cancelled", () -> service.cancel(first.getId()));
        refused("not found", () -> service.cancel(99999));

        forceStatus(second.getId(), AppointmentStatus.BOOKED,
                AppointmentStatus.CHECKED_IN);
        refused("cannot become cancelled", () -> service.cancel(second.getId()));
    }

    private void rescheduleRules() {
        Appointment booked = service.book(2, 1, at(13, 0), null);

        Appointment moved = service.reschedule(booked.getId(), at(13, 30));
        Check.equalTo(at(13, 30), moved.getStartAt(), "Moved");
        Check.equalTo(at(13, 30), loadAppointment(booked.getId()).getStartAt(),
                "Saved in the database");

        service.reschedule(booked.getId(), at(13, 30)); // same time is allowed

        refused("taken", () -> service.reschedule(booked.getId(), at(9, 0)));
        refused("does not work", () -> service.reschedule(booked.getId(), at(16, 0)));
        Check.equalTo(at(13, 30), loadAppointment(booked.getId()).getStartAt(),
                "A refused move changes nothing");

        forceStatus(booked.getId(), AppointmentStatus.BOOKED,
                AppointmentStatus.CHECKED_IN);
        refused("Only booked", () -> service.reschedule(booked.getId(), at(14, 0)));
    }

    private void noShowRules() {
        AppointmentService later = serviceAt(tm, receptionist,
                LocalDateTime.of(2026, 12, 23, 20, 0));

        Appointment booked = service.book(3, 2, at(15, 0), null);

        refused("before it starts", () -> service.markNoShow(booked.getId()));
        later.markNoShow(booked.getId());
        Check.equalTo(AppointmentStatus.NO_SHOW, statusOf(booked.getId()), "No-show");

        refused("cannot become no show", () -> later.markNoShow(booked.getId()));

        Appointment again = service.book(1, 2, at(15, 0), null);
        Check.isTrue(again.getId() > 0, "A no-show frees the slot");
    }

    private void bookInDepartment() {
        Appointment cardiology = service.bookInDepartment(2, 1, at(10, 0), null);
        Check.equalTo(1, cardiology.getDoctorId(), "Cardiology has doctor 1");

        refused("No doctor", () -> service.bookInDepartment(3, 1, at(10, 0), null));
        refused("no active doctors",
                () -> service.bookInDepartment(3, 3, at(10, 0), null));
        refused("No doctor",
                () -> service.bookInDepartment(3, 2, at(9, 0), null)); // before 10:00

        Appointment pediatrics = service.bookInDepartment(1, 2, at(10, 0), null);
        Check.equalTo(2, pediatrics.getDoctorId(), "Pediatrics has doctor 2");
    }

    private void proxyChecksPermissions() {
        Session doctor = sessionFor(Role.DOCTOR,
                EnumSet.of(Permission.CONSULTATION_MANAGE));
        AppointmentService asDoctor =
                new AppointmentServiceProxy(service, new AccessControl(doctor));

        Check.expectThrows(UnauthorizedException.class,
                () -> asDoctor.book(1, 2, at(13, 0), null),
                "A doctor may not book");
        Check.expectThrows(UnauthorizedException.class,
                () -> asDoctor.cancel(1), "A doctor may not cancel");
        Check.isTrue(!asDoctor.findBetween(DAY.atStartOfDay(),
                DAY.plusDays(1).atStartOfDay()).isEmpty(),
                "A doctor may read the schedule");

        AppointmentService nobody = new AppointmentServiceProxy(
                service, new AccessControl(new Session()));
        Check.expectThrows(UnauthorizedException.class,
                () -> nobody.findBetween(DAY.atStartOfDay(),
                        DAY.plusDays(1).atStartOfDay()),
                "Nobody logged in may not read");

        AppointmentService asReceptionist = new AppointmentServiceProxy(
                service, new AccessControl(receptionist));
        Check.isTrue(asReceptionist.book(1, 2, at(13, 0), null).getId() > 0,
                "A receptionist may book");
    }

    /** Scenario 2: ten users, two "copies of the app", one slot. */
    private void twoUsersOneSlot() throws Exception {

        List<Integer> patients = createPatients(10);
        TransactionManager otherTm = new TransactionManager();
        AppointmentService a = service;
        AppointmentService b = serviceAt(otherTm, receptionist,
                LocalDateTime.of(2026, 12, 19, 8, 0));

        int threads = patients.size();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger won = new AtomicInteger();
        AtomicInteger refusedCount = new AtomicInteger();
        List<Future<Object>> results = new ArrayList<>();

        try {
            for (int i = 0; i < threads; i++) {
                int patientId = patients.get(i);
                AppointmentService who = (i % 2 == 0) ? a : b;

                results.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        who.book(patientId, 1, at(14, 0), null);
                        won.incrementAndGet();
                    } catch (BusinessRuleException e) {
                        refusedCount.incrementAndGet();
                    }
                    return null;
                }));
            }

            ready.await();
            go.countDown();

            for (Future<Object> result : results) {
                result.get(30, TimeUnit.SECONDS); // any other exception fails the test
            }
        } finally {
            pool.shutdownNow();
        }

        Check.equalTo(1, won.get(), "Exactly one user gets the slot");
        Check.equalTo(threads - 1, refusedCount.get(),
                "Everyone else is told the slot is taken");
        Check.equalTo(1, activeAppointmentsAt(1, at(14, 0)),
                "The database holds exactly one appointment in that slot");
    }

    // ---------- helpers ----------

    private void refused(String expectedPart, Check.Action action) {
        BusinessRuleException error = Check.expectThrows(
                BusinessRuleException.class, action,
                "Expected a refusal containing: " + expectedPart);
        Check.isTrue(error.getMessage().contains(expectedPart),
                "Message should contain \"" + expectedPart
                        + "\" but was: " + error.getMessage());
    }

    private AppointmentService serviceAt(
            TransactionManager manager, Session session, LocalDateTime now) {

        Clock clock = Clock.fixed(now.atZone(ZONE).toInstant(), ZONE);
        return new AppointmentServiceImpl(manager, new AppointmentDao(),
                new DoctorDao(), new PatientDao(), new ScheduleDao(),
                session, clock);
    }

    private Session sessionFor(Role role, EnumSet<Permission> permissions) {
        // Seed user 2 is the receptionist; any existing id satisfies created_by.
        User user = new User(2, "recep", "H", "S", "Hana Adel", role, true,
                LocalDateTime.of(2026, 12, 1, 0, 0));
        Session session = new Session();
        session.start(user, permissions);
        return session;
    }

    private LocalDateTime at(int hour, int minute) {
        return DAY.atTime(hour, minute);
    }

    private int occupied(List<TimeSlot> slots) {
        return (int) slots.stream().filter(TimeSlot::isOccupied).count();
    }

    private AppointmentStatus statusOf(int appointmentId) {
        return loadAppointment(appointmentId).getStatus();
    }

    private Appointment loadAppointment(int appointmentId) {
        return tm.read(c -> appointmentDao.findById(c, appointmentId)).orElseThrow();
    }

    private void forceStatus(int id, AppointmentStatus from, AppointmentStatus to) {
        tm.write(c -> appointmentDao.updateStatus(c, id, from, to));
    }

    private List<Integer> createPatients(int count) {
        return tm.write(c -> {
            List<Integer> ids = new ArrayList<>();
            for (int i = 1; i <= count; i++) {
                try (PreparedStatement insert = c.prepareStatement(
                        "INSERT INTO patient(full_name, phone, address, "
                                + "date_of_birth, emergency_name, emergency_phone) "
                                + "VALUES (?, ?, 'Test street', '1990-01-01', "
                                + "'Contact', '01099999999')")) {
                    insert.setString(1, "Race Patient " + i);
                    insert.setString(2, "0100000" + (1000 + i));
                    insert.executeUpdate();
                }
                try (PreparedStatement id = c.prepareStatement(
                        "SELECT last_insert_rowid()");
                     ResultSet rs = id.executeQuery()) {
                    rs.next();
                    ids.add(rs.getInt(1));
                }
            }
            return ids;
        });
    }

    private int activeAppointmentsAt(int doctorId, LocalDateTime start) {
        return tm.read(c -> {
            try (PreparedStatement s = c.prepareStatement(
                    "SELECT COUNT(*) FROM appointment WHERE doctor_id = ? "
                            + "AND start_at = ? AND status NOT IN "
                            + "('CANCELLED','NO_SHOW')")) {
                s.setInt(1, doctorId);
                s.setString(2, start.toString());
                try (ResultSet rs = s.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // A leftover temp file is harmless.
        }
    }
}
