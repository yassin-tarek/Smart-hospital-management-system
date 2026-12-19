
package com.careflow.service;

import com.careflow.database.DatabaseInitializer;
import com.careflow.model.Patient;

import java.time.LocalDate;
import java.util.List;

public class PatientServiceTest {

    public static void main(String[] args) throws Exception {

        // Initialize database
        DatabaseInitializer.initialize();

        PatientService patientService = new PatientService();

        System.out.println("===== PATIENT SERVICE TESTS =====");

        // 1. Register a new patient
        String uniqueId = String.valueOf(System.nanoTime());
        String patientName = "PatientServiceTest-" + uniqueId;
        String phone = "TEST-" + uniqueId;

        Patient newPatient = new Patient(
                patientName,
                phone,
                "Alexandria, Egypt",
                LocalDate.of(1995, 5, 20),
                "Ahmed Mohamed",
                "01000000000",
                "No known allergies"
        );

        Patient savedPatient =
                patientService.registerPatient(newPatient);

        check(savedPatient.getId() > 0,
                "Patient registration failed.");

        check(savedPatient.getCode().startsWith("PAT-"),
                "Patient code generation failed.");

        System.out.println("1. Register Patient: PASSED");
        System.out.println("   Patient Code: " + savedPatient.getCode());


        // 2. Retrieve patient by ID
        Patient retrievedPatient =
                patientService.getPatientById(savedPatient.getId());

        check(retrievedPatient != null,
                "Patient retrieval failed.");

        check(retrievedPatient.getFullName().equals(patientName),
                "Retrieved patient name does not match.");

        System.out.println("2. Get Patient By ID: PASSED");


        // 3. Retrieve all patients
        List<Patient> patients =
                patientService.getAllPatients();

        boolean patientFound = patients.stream()
                .anyMatch(p -> p.getId() == savedPatient.getId());

        check(patientFound,
                "New patient was not found in the patient list.");

        System.out.println("3. Get All Patients: PASSED");


        // 4. Update patient information
        Patient updatedPatient = new Patient(
                savedPatient.getId(),
                patientName,
                phone,
                "Updated Address, Alexandria",
                savedPatient.getDateOfBirth(),
                "Mohamed Ahmed",
                "01111111111",
                "Penicillin allergy",
                true,
                savedPatient.getCreatedAt()
        );

        boolean updateResult =
                patientService.updatePatient(updatedPatient);

        check(updateResult,
                "Patient update failed.");

        Patient patientAfterUpdate =
                patientService.getPatientById(savedPatient.getId());

        check(patientAfterUpdate.getAddress()
                        .equals("Updated Address, Alexandria"),
                "Patient address was not updated.");

        check(patientAfterUpdate.getAllergies()
                        .equals("Penicillin allergy"),
                "Patient allergies were not updated.");

        System.out.println("4. Update Patient: PASSED");


        // 5. Search patients
        List<Patient> searchResults =
                patientService.searchPatients(patientName);

        boolean searchFound = searchResults.stream()
                .anyMatch(p -> p.getId() == savedPatient.getId());

        check(searchFound,
                "Patient search failed.");

        System.out.println("5. Search Patients: PASSED");


        // 6. Deactivate patient
        boolean deactivateResult =
                patientService.deactivatePatient(savedPatient.getId());

        check(deactivateResult,
                "Patient deactivation failed.");

        Patient inactivePatient =
                patientService.getPatientById(savedPatient.getId());

        check(inactivePatient != null && !inactivePatient.isActive(),
                "Patient was not deactivated.");

        // Attempt to deactivate again
        boolean secondDeactivate =
                patientService.deactivatePatient(savedPatient.getId());

        check(!secondDeactivate,
                "Already inactive patient should not be deactivated again.");

        System.out.println("6. Deactivate Patient: PASSED");


        System.out.println("=================================");
        System.out.println("ALL PATIENT SERVICE TESTS PASSED!");
        System.out.println("Test Patient ID: " + savedPatient.getId());
    }


    // Helper method to stop the test if something fails
    private static void check(boolean condition, String message) {

        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
