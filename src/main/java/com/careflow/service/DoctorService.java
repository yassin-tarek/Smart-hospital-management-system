package com.careflow.service;

import com.careflow.dao.DoctorDao;
import com.careflow.dao.ScheduleDao;
import com.careflow.database.TransactionManager;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Doctor;
import com.careflow.model.DoctorSchedule;

import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;

public class DoctorService {

    private final DoctorDao doctorDao;
    private final ScheduleDao scheduleDao;
    private final TransactionManager tm;

    public DoctorService() {
        this(new TransactionManager());
    }

    // AppContext passes the one shared TransactionManager here.
    public DoctorService(TransactionManager tm) {
        this.doctorDao = new DoctorDao();
        this.scheduleDao = new ScheduleDao();
        this.tm = tm;
    }


    // 1. Register a new doctor
    public Doctor registerDoctor(Doctor doctor) throws SQLException {

        if (doctor == null) {
            throw new IllegalArgumentException(
                    "Doctor cannot be null.");
        }

        if (doctor.getId() != 0) {
            throw new IllegalArgumentException(
                    "Only new doctors can be registered.");
        }

        return doctorDao.addDoctor(doctor);
    }


    // 2. Get doctor by ID
    public Doctor getDoctorById(int id) throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Doctor ID must be positive.");
        }

        return doctorDao.getDoctorById(id);
    }


    // 3. Get doctor by application user ID
    public Doctor getDoctorByUserId(int userId) throws SQLException {

        if (userId <= 0) {
            throw new IllegalArgumentException(
                    "User ID must be positive.");
        }

        return doctorDao.getDoctorByUserId(userId);
    }


    // 4. Get all doctors
    public List<Doctor> getAllDoctors() throws SQLException {

        return doctorDao.getAllDoctors();
    }


    // 5. Get active doctors only
    public List<Doctor> getActiveDoctors() throws SQLException {

        return doctorDao.getAllDoctors()
                .stream()
                .filter(Doctor::isActive)
                .toList();
    }


    // 6. Update an existing doctor
    public boolean updateDoctor(Doctor doctor) throws SQLException {

        if (doctor == null) {
            throw new IllegalArgumentException(
                    "Doctor cannot be null.");
        }

        if (doctor.getId() <= 0) {
            throw new IllegalArgumentException(
                    "Invalid doctor ID.");
        }

        Doctor existingDoctor =
                doctorDao.getDoctorById(doctor.getId());

        if (existingDoctor == null) {
            return false;
        }

        if (!existingDoctor.isActive()) {
            throw new IllegalStateException(
                    "Cannot update an inactive doctor.");
        }

        return doctorDao.updateDoctor(doctor);
    }


    // 7. Deactivate a doctor
    public boolean deactivateDoctor(int id) throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Doctor ID must be positive.");
        }

        return doctorDao.deactivateDoctor(id);
    }


    // 8. Search doctors
    public List<Doctor> searchDoctors(String keyword)
            throws SQLException {

        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }

        return doctorDao.searchDoctors(keyword.trim());
    }

    // 9. Get the weekly working periods of a doctor
    public List<DoctorSchedule> getSchedule(int doctorId) {

        if (doctorId <= 0) {
            throw new IllegalArgumentException(
                    "Doctor ID must be positive.");
        }

        return tm.read(c -> scheduleDao.findByDoctor(c, doctorId));
    }


    // 10. Replace the whole weekly schedule of a doctor.
    // An empty list means the doctor has no working hours.
    // Delete and insert run in one transaction, so a failure keeps the old schedule.
    public List<DoctorSchedule> setSchedule(
            int doctorId, List<DoctorSchedule> periods)
            throws SQLException {

        if (doctorId <= 0) {
            throw new IllegalArgumentException(
                    "Doctor ID must be positive.");
        }
        if (periods == null) {
            throw new ValidationException("Schedule cannot be null.");
        }

        for (DoctorSchedule period : periods) {
            if (period == null || period.getDoctorId() != doctorId) {
                throw new ValidationException(
                        "Every period must belong to doctor " + doctorId + ".");
            }
        }

        rejectOverlaps(periods);

        Doctor doctor = doctorDao.getDoctorById(doctorId);

        if (doctor == null) {
            throw new BusinessRuleException("Doctor not found.");
        }
        if (!doctor.isActive()) {
            throw new BusinessRuleException(
                    "Cannot change the schedule of an inactive doctor.");
        }

        return tm.write(c -> {
            scheduleDao.deleteByDoctor(c, doctorId);
            for (DoctorSchedule period : periods) {
                scheduleDao.insert(c, period);
            }
            return scheduleDao.findByDoctor(c, doctorId);
        });
    }


    // Two periods on the same weekday may not share any time.
    private void rejectOverlaps(List<DoctorSchedule> periods) {

        List<DoctorSchedule> sorted = periods.stream()
                .sorted(Comparator
                        .comparing(DoctorSchedule::getDayOfWeek)
                        .thenComparing(DoctorSchedule::getStartTime))
                .toList();

        for (int i = 1; i < sorted.size(); i++) {
            if (sorted.get(i - 1).overlaps(sorted.get(i))) {
                throw new ValidationException(
                        "Working periods overlap: "
                                + sorted.get(i - 1) + " and " + sorted.get(i));
            }
        }
    }
}