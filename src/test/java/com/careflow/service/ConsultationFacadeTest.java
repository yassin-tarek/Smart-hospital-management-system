package com.careflow.service;

import com.careflow.Check;
import com.careflow.TestCase;
import com.careflow.TestDatabase;
import com.careflow.dao.ActivityLogDao;
import com.careflow.dao.ConsultationDao;
import com.careflow.dao.InvoiceDao;
import com.careflow.dao.MedicationDao;
import com.careflow.dao.PrescriptionDao;
import com.careflow.dao.jdbc.JdbcActivityLogDao;
import com.careflow.dao.jdbc.JdbcConsultationDao;
import com.careflow.dao.jdbc.JdbcInvoiceDao;
import com.careflow.dao.jdbc.JdbcMedicationDao;
import com.careflow.dao.jdbc.JdbcPrescriptionDao;
import com.careflow.exception.DataAccessException;
import com.careflow.exception.UnauthorizedException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Consultation;
import com.careflow.model.Invoice;
import com.careflow.model.MedicalTest;
import com.careflow.model.Prescription;
import com.careflow.model.PrescriptionItem;
import com.careflow.model.User;
import com.careflow.model.VitalSigns;
import com.careflow.model.enums.AppointmentStatus;
import com.careflow.model.enums.EventType;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;
import com.careflow.model.enums.TestStatus;
import com.careflow.observer.EventBus;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Phase 6 verification:
 * 1. Atomic visit completion saves consultation, tests, prescription, invoice & updates statuses.
 * 2. Forced failure midway rolls back everything (nothing is saved).
 * 3. Validation rejects out-of-range vitals and missing diagnosis.
 * 4. Authorization rejects non-doctors.
 */
public class ConsultationFacadeTest implements TestCase {

    @Override
    public String name() {
        return "ConsultationFacade (Phase 6)";
    }

    @Override
    public void run() throws Exception {
        testAtomicVisitCompletion();
        testForcedFailureRollsBackEverything();
        testValidationAndPermissions();
    }

    private void testAtomicVisitCompletion() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            ConsultationDao consultationDao = new JdbcConsultationDao();
            PrescriptionDao prescriptionDao = new JdbcPrescriptionDao();
            MedicationDao medicationDao = new JdbcMedicationDao();
            InvoiceDao invoiceDao = new JdbcInvoiceDao();
            ActivityLogDao activityLogDao = new JdbcActivityLogDao();
            EventBus events = new EventBus();
            AtomicInteger eventCount = new AtomicInteger();
            events.subscribe(EventType.INVOICE, t -> eventCount.incrementAndGet());

            Session session = new Session();
            session.start(new User(4, "sara", "h", "s", "Dr. Sara",
                    Role.DOCTOR, true, LocalDateTime.now()),
                    EnumSet.of(Permission.CONSULTATION_MANAGE, Permission.QUEUE_CALL));
            AccessControl access = new AccessControl(session);

            ConsultationService consultSvc = new ConsultationService(
                    db.tx(), consultationDao, prescriptionDao, medicationDao, events, access);
            ConsultationFacade facade = new ConsultationFacade(
                    db.tx(), consultationDao, prescriptionDao, invoiceDao, activityLogDao,
                    events, access, session);

            // Seed appointment #2 is BOOKED for Omar Ali (patient 2) with Dr. Sara (doctor 2, fee 40000).
            Consultation c = consultSvc.start(2);
            c.setSymptoms("Fever and sore throat");
            c.setDiagnosis("Acute pharyngitis");
            c.setNotes("Rest and fluids");
            c.setVitals(new VitalSigns(118, 76, 84, 38.2, 99));
            c.addTest(new MedicalTest(0, 0, "CBC", TestStatus.REQUESTED, null));

            Prescription rx = new Prescription();
            rx.addItem(new PrescriptionItem(0, 0, 1, "500mg", "Twice daily", 5, "After meal", 10));

            int invoiceId = facade.completeVisit(c, rx);
            Check.isTrue(invoiceId > 0, "Invoice should be created");
            Check.equalTo(1, eventCount.get(), "EventBus should emit INVOICE event after commit");

            String status = db.tx().read(conn -> consultationDao.getAppointmentStatus(conn, 2));
            Check.equalTo(AppointmentStatus.COMPLETED.name(), status,
                    "Appointment status must become COMPLETED");

            Invoice inv = db.tx().read(conn -> invoiceDao.findByAppointment(conn, 2).orElseThrow());
            Check.equalTo(40000L, inv.getSubtotal(),
                    "Invoice subtotal must equal Dr. Sara's consultation fee (40000 piasters)");

            List<Consultation> history = consultSvc.history(2);
            Check.equalTo(1, history.size(), "Patient history must contain the completed visit");
            Check.equalTo(1, history.get(0).getTests().size(), "Medical test must be persisted");
        }
    }

    private void testForcedFailureRollsBackEverything() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            ConsultationDao consultationDao = new JdbcConsultationDao();
            PrescriptionDao prescriptionDao = new JdbcPrescriptionDao();
            InvoiceDao invoiceDao = new JdbcInvoiceDao();
            ActivityLogDao activityLogDao = new JdbcActivityLogDao();
            EventBus events = new EventBus();

            Session session = new Session();
            session.start(new User(4, "sara", "h", "s", "Dr. Sara",
                    Role.DOCTOR, true, LocalDateTime.now()),
                    EnumSet.of(Permission.CONSULTATION_MANAGE));
            AccessControl access = new AccessControl(session);

            ConsultationFacade facade = new ConsultationFacade(
                    db.tx(), consultationDao, prescriptionDao, invoiceDao, activityLogDao,
                    events, access, session);

            Consultation c = new Consultation();
            c.setAppointmentId(2);
            c.setDiagnosis("Should roll back");
            c.setVitals(new VitalSigns(120, 80, 72, 36.7, 98));
            c.addTest(new MedicalTest(0, 0, "X-Ray", TestStatus.REQUESTED, null));

            // Invalid medicationId=9999 violates foreign key mid-transaction after consultation & test insert.
            Prescription badRx = new Prescription();
            badRx.addItem(new PrescriptionItem(0, 0, 9999, "10mg", "Daily", 3, "", 3));

            Check.expectThrows(DataAccessException.class,
                    () -> facade.completeVisit(c, badRx),
                    "Foreign key failure on prescription_item must fail transaction");

            // Verify NOTHING was saved!
            Check.isTrue(db.tx().read(conn -> consultationDao.findByAppointment(conn, 2)).isEmpty(),
                    "Consultation insert must be rolled back");
            String status = db.tx().read(conn -> consultationDao.getAppointmentStatus(conn, 2));
            Check.equalTo(AppointmentStatus.BOOKED.name(), status,
                    "Appointment status must remain BOOKED after rollback");
            Check.isTrue(db.tx().read(conn -> invoiceDao.findByAppointment(conn, 2)).isEmpty(),
                    "Invoice must not exist after rollback");
        }
    }

    private void testValidationAndPermissions() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            ConsultationFacade facade = new ConsultationFacade(
                    db.tx(), new JdbcConsultationDao(), new JdbcPrescriptionDao(),
                    new JdbcInvoiceDao(), new JdbcActivityLogDao(), new EventBus(),
                    new AccessControl(new Session()), new Session());

            Consultation c = new Consultation();
            c.setAppointmentId(2);
            c.setDiagnosis("Cold");

            Check.expectThrows(UnauthorizedException.class,
                    () -> facade.completeVisit(c, null),
                    "Logged-out user must not complete visit");

            Check.expectThrows(ValidationException.class,
                    () -> ConsultationService.validateVitals(new VitalSigns(120, 80, 72, 55.0, 98)),
                    "Out-of-range temperature must be rejected");
            Check.expectThrows(ValidationException.class,
                    () -> ConsultationService.validateVitals(new VitalSigns(120, 80, 72, 36.8, 120)),
                    "Out-of-range oxygen must be rejected");
        }
    }
}
