package com.careflow.service;

import com.careflow.dao.ConsultationDao;
import com.careflow.dao.MedicationDao;
import com.careflow.dao.PrescriptionDao;
import com.careflow.database.TransactionManager;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Consultation;
import com.careflow.model.ConsultationAppointmentView;
import com.careflow.model.MedicalTest;
import com.careflow.model.Medication;
import com.careflow.model.Prescription;
import com.careflow.model.VitalSigns;
import com.careflow.model.enums.AppointmentStatus;
import com.careflow.model.enums.EventType;
import com.careflow.model.enums.Permission;
import com.careflow.observer.EventBus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Business rules for starting/saving consultations, viewing patient history,
 * and recording diagnostic test results. Knows nothing about JavaFX.
 */
public class ConsultationService {

    private final TransactionManager tx;
    private final ConsultationDao consultationDao;
    private final PrescriptionDao prescriptionDao;
    private final MedicationDao medicationDao;
    private final EventBus events;
    private final AccessControl access;

    public ConsultationService(TransactionManager tx,
                               ConsultationDao consultationDao,
                               PrescriptionDao prescriptionDao,
                               MedicationDao medicationDao,
                               EventBus events,
                               AccessControl access) {
        this.tx = tx;
        this.consultationDao = consultationDao;
        this.prescriptionDao = prescriptionDao;
        this.medicationDao = medicationDao;
        this.events = events;
        this.access = access;
    }

    public List<Medication> availableMedications() {
        access.require(Permission.CONSULTATION_MANAGE);
        return tx.read(medicationDao::findActive);
    }

    public List<ConsultationAppointmentView> activeAppointments(Integer doctorUserId) {
        access.require(Permission.CONSULTATION_MANAGE);
        return tx.read(conn -> consultationDao.findActiveAppointments(conn, doctorUserId));
    }

    public Optional<Consultation> findByAppointment(int appointmentId) {
        access.require(Permission.CONSULTATION_MANAGE);
        return tx.read(conn -> consultationDao.findByAppointment(conn, appointmentId));
    }

    public Optional<Prescription> findPrescriptionByConsultation(int consultationId) {
        access.require(Permission.CONSULTATION_MANAGE);
        return tx.read(conn -> prescriptionDao.findByConsultation(conn, consultationId));
    }

    /** Starts a visit for a checked-in (or booked) appointment and sets it IN_PROGRESS. */
    public Consultation start(int appointmentId) {
        access.require(Permission.CONSULTATION_MANAGE);
        if (appointmentId <= 0) {
            throw new ValidationException("Select a valid appointment.");
        }

        Consultation started = tx.write(conn -> {
            String status = consultationDao.getAppointmentStatus(conn, appointmentId);
            if (status == null) {
                throw new BusinessRuleException("Appointment not found.");
            }
            if (AppointmentStatus.COMPLETED.name().equals(status)
                    || AppointmentStatus.CANCELLED.name().equals(status)
                    || AppointmentStatus.NO_SHOW.name().equals(status)) {
                throw new BusinessRuleException(
                        "Cannot start a consultation for an appointment with status " + status + ".");
            }

            Optional<Consultation> existing = consultationDao.findByAppointment(conn, appointmentId);
            if (existing.isPresent()) {
                if (!AppointmentStatus.IN_PROGRESS.name().equals(status)) {
                    consultationDao.updateAppointmentStatus(conn, appointmentId,
                            AppointmentStatus.IN_PROGRESS.name());
                    consultationDao.markQueueInConsultationByAppointment(conn, appointmentId);
                }
                return existing.get();
            }

            Consultation c = new Consultation();
            c.setAppointmentId(appointmentId);
            c.setStartedAt(LocalDateTime.now().withSecond(0).withNano(0));
            int id = consultationDao.insert(conn, c);
            c.setId(id);

            consultationDao.updateAppointmentStatus(conn, appointmentId,
                    AppointmentStatus.IN_PROGRESS.name());
            consultationDao.markQueueInConsultationByAppointment(conn, appointmentId);
            return c;
        });

        events.publish(EventType.APPOINTMENT);
        events.publish(EventType.QUEUE);
        return started;
    }

    /** Saves consultation notes and vitals as a draft without completing the visit. */
    public Consultation save(Consultation consultation) {
        access.require(Permission.CONSULTATION_MANAGE);
        if (consultation == null || consultation.getAppointmentId() <= 0) {
            throw new ValidationException("Consultation requires a valid appointment.");
        }
        validateVitals(consultation.getVitals());

        return tx.write(conn -> {
            if (consultation.getId() <= 0) {
                Optional<Consultation> existing =
                        consultationDao.findByAppointment(conn, consultation.getAppointmentId());
                if (existing.isPresent()) {
                    consultation.setId(existing.get().getId());
                    if (consultation.getStartedAt() == null) {
                        consultation.setStartedAt(existing.get().getStartedAt());
                    }
                    consultationDao.update(conn, consultation);
                } else {
                    if (consultation.getStartedAt() == null) {
                        consultation.setStartedAt(LocalDateTime.now().withSecond(0).withNano(0));
                    }
                    consultationDao.insert(conn, consultation);
                }
            } else {
                if (consultation.getStartedAt() == null) {
                    consultation.setStartedAt(LocalDateTime.now().withSecond(0).withNano(0));
                }
                consultationDao.update(conn, consultation);
            }

            for (MedicalTest test : consultation.getTests()) {
                if (test.getId() <= 0) {
                    if (test.getTestName() == null || test.getTestName().isBlank()) {
                        throw new ValidationException("Test name cannot be empty.");
                    }
                    test.setConsultationId(consultation.getId());
                    consultationDao.insertTest(conn, test);
                }
            }
            return consultation;
        });
    }

    public List<Consultation> history(int patientId) {
        access.require(Permission.CONSULTATION_MANAGE);
        if (patientId <= 0) {
            throw new ValidationException("Invalid patient ID.");
        }
        return tx.read(conn -> consultationDao.findByPatient(conn, patientId));
    }

    public List<MedicalTest> pendingTests() {
        access.require(Permission.CONSULTATION_MANAGE);
        return tx.read(consultationDao::findPendingTests);
    }

    public void recordTestResult(int testId, String result) {
        access.require(Permission.CONSULTATION_MANAGE);
        if (testId <= 0) {
            throw new ValidationException("Select a valid test.");
        }
        if (result == null || result.isBlank()) {
            throw new ValidationException("Enter the test result.");
        }
        tx.write(conn -> {
            consultationDao.updateTestResult(conn, testId, result.trim());
            return null;
        });
    }

    /** Shared vitals validation matching the SQLite CHECK constraints. */
    public static void validateVitals(VitalSigns v) {
        if (v == null) {
            return;
        }
        if (v.getSystolic() != null && v.getSystolic() <= 0) {
            throw new ValidationException("Systolic blood pressure must be positive.");
        }
        if (v.getDiastolic() != null && v.getDiastolic() <= 0) {
            throw new ValidationException("Diastolic blood pressure must be positive.");
        }
        if (v.getHeartRate() != null && v.getHeartRate() <= 0) {
            throw new ValidationException("Heart rate must be positive.");
        }
        if (v.getTemperature() != null && (v.getTemperature() < 30.0 || v.getTemperature() > 45.0)) {
            throw new ValidationException("Temperature must be between 30 and 45 C.");
        }
        if (v.getOxygen() != null && (v.getOxygen() < 0 || v.getOxygen() > 100)) {
            throw new ValidationException("Oxygen saturation must be between 0 and 100%.");
        }
    }
}
