
package com.careflow.service;

import com.careflow.dao.DoctorDao;
import com.careflow.model.Doctor;

import java.sql.SQLException;
import java.util.List;

public class DoctorService {

    private final DoctorDao doctorDao;

    public DoctorService() {
        this.doctorDao = new DoctorDao();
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
}
