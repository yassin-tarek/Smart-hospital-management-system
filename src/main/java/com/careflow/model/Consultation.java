package com.careflow.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Medical record of a single visit, composing VitalSigns and owning MedicalTests. */
public class Consultation {

    private int id;
    private int appointmentId;
    private String symptoms;
    private VitalSigns vitals;
    private String diagnosis;
    private String notes;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private List<MedicalTest> tests = new ArrayList<>();

    public Consultation() {
        this.vitals = new VitalSigns();
    }

    public Consultation(int id, int appointmentId, String symptoms, VitalSigns vitals,
                        String diagnosis, String notes, LocalDateTime startedAt,
                        LocalDateTime completedAt, List<MedicalTest> tests) {
        this.id = id;
        this.appointmentId = appointmentId;
        this.symptoms = symptoms;
        this.vitals = vitals == null ? new VitalSigns() : vitals;
        this.diagnosis = diagnosis;
        this.notes = notes;
        this.startedAt = startedAt;
        this.completedAt = completedAt;
        this.tests = tests == null ? new ArrayList<>() : new ArrayList<>(tests);
    }

    public void addTest(MedicalTest test) {
        if (test != null) {
            tests.add(test);
        }
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getAppointmentId() {
        return appointmentId;
    }

    public void setAppointmentId(int appointmentId) {
        this.appointmentId = appointmentId;
    }

    public String getSymptoms() {
        return symptoms;
    }

    public void setSymptoms(String symptoms) {
        this.symptoms = symptoms;
    }

    public VitalSigns getVitals() {
        return vitals;
    }

    public void setVitals(VitalSigns vitals) {
        this.vitals = vitals == null ? new VitalSigns() : vitals;
    }

    public String getDiagnosis() {
        return diagnosis;
    }

    public void setDiagnosis(String diagnosis) {
        this.diagnosis = diagnosis;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public List<MedicalTest> getTests() {
        return tests;
    }

    public void setTests(List<MedicalTest> tests) {
        this.tests = tests == null ? new ArrayList<>() : new ArrayList<>(tests);
    }
}
