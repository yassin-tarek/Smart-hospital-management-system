package com.careflow.service.impl;

import com.careflow.dao.AppointmentDao;
import com.careflow.dao.DoctorDao;
import com.careflow.dao.PatientDao;
import com.careflow.dao.ScheduleDao;
import com.careflow.database.TransactionManager;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.DataAccessException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Appointment;
import com.careflow.model.Doctor;
import com.careflow.model.DoctorSchedule;
import com.careflow.model.Patient;
import com.careflow.model.TimeSlot;
import com.careflow.model.enums.AppointmentStatus;
import com.careflow.service.AppointmentService;
import com.careflow.service.Session;
import com.careflow.state.AppointmentStates;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The booking rules.
 *
 * Checks that never change during a booking (patient, doctor, working hours)
 * run first, outside the transaction. The checks that other users can change
 * at the same moment (is the slot still free?) run in the same transaction as
 * the insert, so two users can never both get the slot.
 */
public class AppointmentServiceImpl implements AppointmentService {

    private static final String SLOT_TAKEN =
            "This time slot has just been taken. Please choose another.";

    private static final String CHANGED_BY_OTHER =
            "This appointment was just changed by someone else. "
                    + "Refresh and try again.";

    /** The slot is gone. bookInDepartment catches it to try the next doctor. */
    private static final class SlotUnavailableException
            extends BusinessRuleException {

        SlotUnavailableException() {
            super(SLOT_TAKEN);
        }
    }

    /** Reads that can fail with SQLException. */
    private interface Lookup<T> {
        T get() throws SQLException;
    }

    private final TransactionManager tm;
    private final AppointmentDao appointmentDao;
    private final DoctorDao doctorDao;
    private final PatientDao patientDao;
    private final ScheduleDao scheduleDao;
    private final Session session;
    private final Clock clock;

    public AppointmentServiceImpl(TransactionManager tm, Session session) {
        this(tm, new AppointmentDao(), new DoctorDao(), new PatientDao(),
                new ScheduleDao(), session, Clock.systemDefaultZone());
    }

    // Everything can be replaced, so tests can use a fixed clock.
    public AppointmentServiceImpl(
            TransactionManager tm,
            AppointmentDao appointmentDao,
            DoctorDao doctorDao,
            PatientDao patientDao,
            ScheduleDao scheduleDao,
            Session session,
            Clock clock) {

        this.tm = tm;
        this.appointmentDao = appointmentDao;
        this.doctorDao = doctorDao;
        this.patientDao = patientDao;
        this.scheduleDao = scheduleDao;
        this.session = session;
        this.clock = clock;
    }

    // ---------- slots ----------

    @Override
    public List<TimeSlot> availableSlots(int doctorId, LocalDate date) {

        if (date == null) {
            throw new ValidationException("Date is required.");
        }

        Doctor doctor = requireActiveDoctor(doctorId);
        int length = doctor.getSlotMinutes();

        List<DoctorSchedule> periods = tm.read(c ->
                scheduleDao.findByDoctorAndDay(c, doctorId, date.getDayOfWeek()));

        LocalDateTime dayStart = date.atStartOfDay();
        List<Appointment> taken = tm.read(c ->
                appointmentDao.findOverlapping(
                        c, doctorId, dayStart, dayStart.plusDays(1), 0));

        LocalDateTime now = now();
        List<TimeSlot> slots = new ArrayList<>();

        for (DoctorSchedule period : periods) {

            LocalDateTime cursor = date.atTime(period.getStartTime());
            LocalDateTime closing = date.atTime(period.getEndTime());

            while (!cursor.plusMinutes(length).isAfter(closing)) {

                LocalDateTime slotStart = cursor;
                LocalDateTime slotEnd = cursor.plusMinutes(length);

                if (!slotStart.isBefore(now)) {
                    boolean occupied = taken.stream().anyMatch(a ->
                            a.getStartAt().isBefore(slotEnd)
                                    && a.getEndAt().isAfter(slotStart));
                    slots.add(new TimeSlot(slotStart, slotEnd, occupied));
                }
                cursor = slotEnd;
            }
        }

        slots.sort(Comparator.comparing(TimeSlot::getStart));
        return slots;
    }

    // ---------- booking ----------

    @Override
    public Appointment book(int patientId, int doctorId,
                            LocalDateTime start, String reason) {

        LocalDateTime begin = requireFutureTime(start);
        requireActivePatient(patientId);
        Doctor doctor = requireActiveDoctor(doctorId);

        String problem = bookingProblem(begin, doctor, loadSchedule(doctorId));
        if (problem != null) {
            throw new BusinessRuleException(problem);
        }

        return saveNew(patientId, doctor, begin, reason);
    }

    @Override
    public Appointment bookInDepartment(int patientId, int departmentId,
                                        LocalDateTime start, String reason) {

        LocalDateTime begin = requireFutureTime(start);
        requireActivePatient(patientId);

        List<Doctor> doctors = lookup(doctorDao::getAllDoctors).stream()
                .filter(d -> d.isActive() && d.getDepartmentId() == departmentId)
                .sorted(Comparator.comparingInt(Doctor::getId))
                .toList();

        if (doctors.isEmpty()) {
            throw new BusinessRuleException(
                    "This department has no active doctors.");
        }

        for (Doctor doctor : doctors) {

            if (bookingProblem(begin, doctor, loadSchedule(doctor.getId())) != null) {
                continue; // not working at that time
            }

            try {
                return saveNew(patientId, doctor, begin, reason);
            } catch (SlotUnavailableException taken) {
                // try the next doctor
            }
        }

        throw new BusinessRuleException(
                "No doctor in this department is free at that time.");
    }

    @Override
    public Appointment reschedule(int appointmentId, LocalDateTime newStart) {

        LocalDateTime begin = requireFutureTime(newStart);

        Appointment current = requireAppointment(appointmentId);
        AppointmentStates.requireCanReschedule(current.getStatus());

        Doctor doctor = requireActiveDoctor(current.getDoctorId());

        String problem = bookingProblem(
                begin, doctor, loadSchedule(doctor.getId()));
        if (problem != null) {
            throw new BusinessRuleException(problem);
        }

        LocalDateTime end = begin.plusMinutes(doctor.getSlotMinutes());

        try {
            tm.write(c -> {
                // Read again inside the transaction: it may have changed.
                Appointment fresh = appointmentDao.findById(c, appointmentId)
                        .orElseThrow(() -> new BusinessRuleException(
                                "Appointment not found."));
                AppointmentStates.requireCanReschedule(fresh.getStatus());

                if (!appointmentDao.findOverlapping(c, doctor.getId(),
                        begin, end, appointmentId).isEmpty()) {
                    throw new SlotUnavailableException();
                }
                if (!appointmentDao.findOverlappingForPatient(c,
                        fresh.getPatientId(), begin, end, appointmentId)
                        .isEmpty()) {
                    throw new BusinessRuleException(
                            "This patient already has an appointment at that time.");
                }
                if (appointmentDao.reschedule(c, appointmentId, begin, end) == 0) {
                    throw new BusinessRuleException(CHANGED_BY_OTHER);
                }
                return null;
            });
        } catch (DataAccessException e) {
            throw translateSlotError(e);
        }

        return new Appointment(
                appointmentId, current.getPatientId(), doctor.getId(),
                begin, end, AppointmentStatus.BOOKED,
                false, current.getReason(), current.getCreatedBy());
    }

    // ---------- status changes ----------

    @Override
    public void cancel(int appointmentId) {
        changeStatus(appointmentId, AppointmentStatus.CANCELLED);
    }

    @Override
    public void markNoShow(int appointmentId) {
        changeStatus(appointmentId, AppointmentStatus.NO_SHOW);
    }

    private void changeStatus(int appointmentId, AppointmentStatus next) {

        LocalDateTime now = now();

        tm.write(c -> {
            Appointment appointment = appointmentDao.findById(c, appointmentId)
                    .orElseThrow(() -> new BusinessRuleException(
                            "Appointment not found."));

            AppointmentStates.requireMove(appointment.getStatus(), next);

            if (next == AppointmentStatus.NO_SHOW
                    && appointment.getStatus() == AppointmentStatus.BOOKED
                    && appointment.getStartAt().isAfter(now)) {
                throw new BusinessRuleException(
                        "An appointment cannot be marked as no-show "
                                + "before it starts.");
            }

            if (appointmentDao.updateStatus(
                    c, appointmentId, appointment.getStatus(), next) == 0) {
                throw new BusinessRuleException(CHANGED_BY_OTHER);
            }
            return null;
        });
    }

    // ---------- reading ----------

    @Override
    public List<Appointment> findBetween(LocalDateTime from, LocalDateTime to) {
        requireRange(from, to);
        return tm.read(c -> appointmentDao.findBetween(c, from, to));
    }

    @Override
    public List<Appointment> findByDoctorBetween(
            int doctorId, LocalDateTime from, LocalDateTime to) {
        requireRange(from, to);
        return tm.read(c ->
                appointmentDao.findByDoctorBetween(c, doctorId, from, to));
    }

    @Override
    public List<Appointment> findByPatient(int patientId) {
        return tm.read(c -> appointmentDao.findByPatient(c, patientId));
    }

    // ---------- the booking transaction ----------

    private Appointment saveNew(int patientId, Doctor doctor,
                                LocalDateTime begin, String reason) {

        LocalDateTime end = begin.plusMinutes(doctor.getSlotMinutes());
        int createdBy = session.getCurrentUser().getId();

        Appointment appointment = new Appointment(
                patientId, doctor.getId(), begin, end, false, reason, createdBy);

        try {
            int id = tm.write(c -> {
                // Check and insert in ONE transaction: the second user waits
                // here, then sees the first user's appointment and is refused.
                if (!appointmentDao.findOverlapping(
                        c, doctor.getId(), begin, end, 0).isEmpty()) {
                    throw new SlotUnavailableException();
                }
                if (!appointmentDao.findOverlappingForPatient(
                        c, patientId, begin, end, 0).isEmpty()) {
                    throw new BusinessRuleException(
                            "This patient already has an appointment at that time.");
                }
                return appointmentDao.insert(c, appointment);
            });

            return new Appointment(id, patientId, doctor.getId(), begin, end,
                    AppointmentStatus.BOOKED, false, reason, createdBy);

        } catch (DataAccessException e) {
            // The unique index is the last line of defence.
            throw translateSlotError(e);
        }
    }

    private RuntimeException translateSlotError(DataAccessException e) {
        return TransactionManager.isConstraintViolation(e)
                ? new SlotUnavailableException()
                : e;
    }

    // ---------- rules that do not change during a booking ----------

    /** Returns null when the doctor can take this start time, else a message. */
    private String bookingProblem(LocalDateTime begin, Doctor doctor,
                                  List<DoctorSchedule> periods) {

        LocalDateTime end = begin.plusMinutes(doctor.getSlotMinutes());

        for (DoctorSchedule period : periods) {
            if (period.covers(begin, end)) {

                long offset = Duration.between(
                        begin.toLocalDate().atTime(period.getStartTime()),
                        begin).toMinutes();

                if (offset % doctor.getSlotMinutes() == 0) {
                    return null;
                }
                return "Appointments with " + doctor.getDisplayName()
                        + " start every " + doctor.getSlotMinutes()
                        + " minutes from " + period.getStartTime() + ".";
            }
        }
        return doctor.getDisplayName() + " does not work at that time.";
    }

    private LocalDateTime requireFutureTime(LocalDateTime time) {

        if (time == null) {
            throw new ValidationException("Appointment time is required.");
        }

        LocalDateTime begin = time.truncatedTo(ChronoUnit.MINUTES);

        if (begin.isBefore(now())) {
            throw new BusinessRuleException(
                    "The appointment time cannot be in the past.");
        }
        return begin;
    }

    private void requireRange(LocalDateTime from, LocalDateTime to) {
        if (from == null || to == null || !to.isAfter(from)) {
            throw new ValidationException(
                    "Choose a start and a later end for the period.");
        }
    }

    private Patient requireActivePatient(int patientId) {

        if (patientId <= 0) {
            throw new ValidationException("Choose a patient.");
        }

        Patient patient = lookup(() -> patientDao.getPatientById(patientId));

        if (patient == null) {
            throw new BusinessRuleException("Patient not found.");
        }
        if (!patient.isActive()) {
            throw new BusinessRuleException("This patient record is inactive.");
        }
        return patient;
    }

    private Doctor requireActiveDoctor(int doctorId) {

        if (doctorId <= 0) {
            throw new ValidationException("Choose a doctor.");
        }

        Doctor doctor = lookup(() -> doctorDao.getDoctorById(doctorId));

        if (doctor == null) {
            throw new BusinessRuleException("Doctor not found.");
        }
        if (!doctor.isActive()) {
            throw new BusinessRuleException("This doctor is not active.");
        }
        return doctor;
    }

    private Appointment requireAppointment(int appointmentId) {
        return tm.read(c -> appointmentDao.findById(c, appointmentId))
                .orElseThrow(() ->
                        new BusinessRuleException("Appointment not found."));
    }

    private List<DoctorSchedule> loadSchedule(int doctorId) {
        return tm.read(c -> scheduleDao.findByDoctor(c, doctorId));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
    }

    // The older DAOs open their own connection and throw SQLException.
    private <T> T lookup(Lookup<T> query) {
        try {
            return query.get();
        } catch (SQLException e) {
            throw new DataAccessException("Could not read from the database.", e);
        }
    }
}
