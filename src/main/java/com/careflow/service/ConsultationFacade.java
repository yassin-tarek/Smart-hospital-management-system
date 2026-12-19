package com.careflow.service;

import com.careflow.dao.ActivityLogDao;
import com.careflow.dao.ConsultationDao;
import com.careflow.dao.InvoiceDao;
import com.careflow.dao.PrescriptionDao;
import com.careflow.database.TransactionManager;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Consultation;
import com.careflow.model.ConsultationAppointmentView;
import com.careflow.model.Invoice;
import com.careflow.model.InvoiceItem;
import com.careflow.model.MedicalTest;
import com.careflow.model.Prescription;
import com.careflow.model.PrescriptionItem;
import com.careflow.model.enums.AppointmentStatus;
import com.careflow.model.enums.EventType;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.PrescriptionStatus;
import com.careflow.observer.EventBus;
import com.careflow.service.builder.InvoiceBuilder;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Facade pattern: completes an entire patient visit inside ONE database transaction.
 * It calls DAOs directly (never other services) so if any step fails midway,
 * everything is rolled back and the database stays completely consistent.
 */
public class ConsultationFacade {

    private final TransactionManager tx;
    private final ConsultationDao consultationDao;
    private final PrescriptionDao prescriptionDao;
    private final InvoiceDao invoiceDao;
    private final ActivityLogDao activityLogDao;
    private final EventBus events;
    private final AccessControl access;
    private final Session session;

    public ConsultationFacade(TransactionManager tx,
                              ConsultationDao consultationDao,
                              PrescriptionDao prescriptionDao,
                              InvoiceDao invoiceDao,
                              ActivityLogDao activityLogDao,
                              EventBus events,
                              AccessControl access,
                              Session session) {
        this.tx = tx;
        this.consultationDao = consultationDao;
        this.prescriptionDao = prescriptionDao;
        this.invoiceDao = invoiceDao;
        this.activityLogDao = activityLogDao;
        this.events = events;
        this.access = access;
        this.session = session;
    }

    /**
     * Atomically saves the consultation, requested tests, optional prescription,
     * marks the appointment COMPLETED, marks its queue entry DONE, creates the
     * consultation invoice via InvoiceBuilder, and logs the activity.
     *
     * @return the ID of the visit's invoice
     */
    public int completeVisit(Consultation consultation, Prescription prescription) {
        access.require(Permission.CONSULTATION_MANAGE);

        if (consultation == null || consultation.getAppointmentId() <= 0) {
            throw new ValidationException("Consultation requires a valid appointment.");
        }
        if (consultation.getDiagnosis() == null || consultation.getDiagnosis().isBlank()) {
            throw new ValidationException("Enter a diagnosis before completing the visit.");
        }
        ConsultationService.validateVitals(consultation.getVitals());
        validatePrescription(prescription);

        int actorId = session.getCurrentUser().getId();
        LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);

        int invoiceId = tx.write(conn -> {
            int appointmentId = consultation.getAppointmentId();
            ConsultationAppointmentView appt = consultationDao
                    .findAppointmentSummary(conn, appointmentId)
                    .orElseThrow(() -> new BusinessRuleException("Appointment not found."));

            String status = appt.status();
            if (AppointmentStatus.COMPLETED.name().equals(status)) {
                throw new BusinessRuleException("This appointment is already completed.");
            }
            if (AppointmentStatus.CANCELLED.name().equals(status)
                    || AppointmentStatus.NO_SHOW.name().equals(status)) {
                throw new BusinessRuleException(
                        "Cannot complete an appointment with status " + status + ".");
            }

            // 1. Save or update consultation
            consultation.setCompletedAt(now);
            Optional<Consultation> existing = consultationDao.findByAppointment(conn, appointmentId);
            if (existing.isPresent()) {
                consultation.setId(existing.get().getId());
                if (consultation.getStartedAt() == null) {
                    consultation.setStartedAt(existing.get().getStartedAt());
                }
                consultationDao.update(conn, consultation);
            } else {
                if (consultation.getStartedAt() == null) {
                    consultation.setStartedAt(now);
                }
                consultationDao.insert(conn, consultation);
            }

            // 2. Insert new medical tests
            for (MedicalTest test : consultation.getTests()) {
                if (test.getId() <= 0) {
                    if (test.getTestName() == null || test.getTestName().isBlank()) {
                        throw new ValidationException("Test name cannot be empty.");
                    }
                    test.setConsultationId(consultation.getId());
                    consultationDao.insertTest(conn, test);
                }
            }

            // 3. Insert prescription and items (if any medications prescribed)
            if (prescription != null && !prescription.getItems().isEmpty()) {
                Optional<Prescription> existingRx =
                        prescriptionDao.findByConsultation(conn, consultation.getId());
                if (existingRx.isPresent()) {
                    throw new BusinessRuleException(
                            "A prescription already exists for this consultation.");
                }
                prescription.setConsultationId(consultation.getId());
                prescription.setStatus(PrescriptionStatus.PENDING);
                prescriptionDao.insert(conn, prescription);

                for (PrescriptionItem item : prescription.getItems()) {
                    item.setPrescriptionId(prescription.getId());
                    prescriptionDao.insertItem(conn, item);
                }
            }

            // 4. Transition appointment -> COMPLETED and queue_entry -> DONE
            consultationDao.updateAppointmentStatus(conn, appointmentId,
                    AppointmentStatus.COMPLETED.name());
            consultationDao.markQueueDoneByAppointment(conn, appointmentId);

            // 5. Build and persist the visit invoice (if none exists yet)
            Optional<Invoice> existingInvoice =
                    invoiceDao.findByAppointment(conn, appointmentId);
            int createdInvoiceId;
            if (existingInvoice.isPresent()) {
                createdInvoiceId = existingInvoice.get().getId();
            } else {
                Invoice invoice = new InvoiceBuilder()
                        .forPatient(appt.patientId())
                        .forAppointment(appointmentId)
                        .createdBy(actorId)
                        .addConsultationFee("Consultation fee - " + appt.doctorName(),
                                appt.consultationFee())
                        .build();
                createdInvoiceId = invoiceDao.insert(conn, invoice);
                for (InvoiceItem line : invoice.getItems()) {
                    line.setInvoiceId(createdInvoiceId);
                    invoiceDao.insertItem(conn, line);
                }
            }

            // 6. Log audit activity
            activityLogDao.log(conn, actorId, "CONSULTATION_COMPLETE",
                    "Appointment #" + appointmentId + " / " + appt.patientName()
                            + " (Invoice #" + createdInvoiceId + ")");

            return createdInvoiceId;
        });

        // Notify live observers only AFTER the transaction committed cleanly.
        events.publish(EventType.APPOINTMENT);
        events.publish(EventType.QUEUE);
        events.publish(EventType.INVOICE);
        if (prescription != null && !prescription.getItems().isEmpty()) {
            events.publish(EventType.STOCK);
        }
        return invoiceId;
    }

    private static void validatePrescription(Prescription prescription) {
        if (prescription == null || prescription.getItems().isEmpty()) {
            return;
        }
        for (PrescriptionItem item : prescription.getItems()) {
            if (item.getMedicationId() <= 0) {
                throw new ValidationException("Select a medication for every prescription line.");
            }
            if (item.getDosage() == null || item.getDosage().isBlank()) {
                throw new ValidationException("Dosage is required for every medication.");
            }
            if (item.getFrequency() == null || item.getFrequency().isBlank()) {
                throw new ValidationException("Frequency is required for every medication.");
            }
            if (item.getDurationDays() <= 0) {
                throw new ValidationException("Duration must be at least 1 day.");
            }
            if (item.getQuantity() <= 0) {
                throw new ValidationException("Prescribed quantity must be positive.");
            }
        }
    }
}
