
package com.careflow.service;

import com.careflow.dao.PatientDao;
import com.careflow.model.Patient;

import java.sql.SQLException;
import java.util.List;

public class PatientService {

    private final PatientDao patientDao;

    // Constructor
    public PatientService() {
        this.patientDao = new PatientDao();
    }


    // 1. Register a new patient
    public Patient registerPatient(Patient patient) throws SQLException {

        if (patient == null) {
            throw new IllegalArgumentException(
                    "Patient cannot be null."
            );
        }

        if (patient.getId() != 0) {
            throw new IllegalArgumentException(
                    "Only new patients can be registered."
            );
        }

        return patientDao.addPatient(patient);
    }


    // 2. Get a patient by ID
    public Patient getPatientById(int id) throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Patient ID must be positive."
            );
        }

        return patientDao.getPatientById(id);
    }


    // 3. Get all patients
    public List<Patient> getAllPatients() throws SQLException {

        return patientDao.getAllPatients();
    }


    // 4. Update an existing patient
    public boolean updatePatient(Patient patient) throws SQLException {

        if (patient == null) {
            throw new IllegalArgumentException(
                    "Patient cannot be null."
            );
        }

        if (patient.getId() <= 0) {
            throw new IllegalArgumentException(
                    "Invalid patient ID."
            );
        }

        // Check whether the patient exists
        Patient existingPatient =
                patientDao.getPatientById(patient.getId());

        if (existingPatient == null) {
            return false;
        }

        // Do not update inactive patients
        if (!existingPatient.isActive()) {
            throw new IllegalStateException(
                    "Cannot update an inactive patient."
            );
        }

        return patientDao.updatePatient(patient);
    }


    // 5. Deactivate a patient
    public boolean deactivatePatient(int id) throws SQLException {

        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Patient ID must be positive."
            );
        }

        return patientDao.deactivatePatient(id);
    }


    // 6. Search patients
    public List<Patient> searchPatients(String keyword)
            throws SQLException {

        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }

        return patientDao.searchPatients(keyword.trim());
    }

}
