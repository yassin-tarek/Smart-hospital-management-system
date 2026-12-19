package com.careflow.service;

import com.careflow.Check;
import com.careflow.TestCase;
import com.careflow.TestDatabase;
import com.careflow.dao.ActivityLogDao;
import com.careflow.dao.ConsultationDao;
import com.careflow.dao.InvoiceDao;
import com.careflow.dao.MedicationDao;
import com.careflow.dao.PaymentDao;
import com.careflow.dao.PrescriptionDao;
import com.careflow.dao.ServiceItemDao;
import com.careflow.dao.jdbc.JdbcActivityLogDao;
import com.careflow.dao.jdbc.JdbcConsultationDao;
import com.careflow.dao.jdbc.JdbcInvoiceDao;
import com.careflow.dao.jdbc.JdbcMedicationDao;
import com.careflow.dao.jdbc.JdbcPaymentDao;
import com.careflow.dao.jdbc.JdbcPrescriptionDao;
import com.careflow.dao.jdbc.JdbcServiceItemDao;
import com.careflow.exception.BusinessRuleException;
import com.careflow.model.Consultation;
import com.careflow.model.Invoice;
import com.careflow.model.Medication;
import com.careflow.model.Prescription;
import com.careflow.model.PrescriptionItem;
import com.careflow.model.User;
import com.careflow.model.enums.InvoiceStatus;
import com.careflow.model.enums.PaymentMethod;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;
import com.careflow.observer.EventBus;
import com.careflow.service.impl.BillingServiceImpl;
import com.careflow.service.impl.PharmacyServiceImpl;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Concurrency scenarios 3 & 4 from the design brief using CountDownLatch:
 * - Scenario 3: concurrent dispensing of limited stock never drops stock below 0.
 * - Scenario 4: concurrent payments against the same invoice never overpay.
 */
public class ConcurrencyTest implements TestCase {

    @Override
    public String name() {
        return "Concurrency Scenarios 3 & 4 (Dispensing & Payments)";
    }

    @Override
    public void run() throws Exception {
        testConcurrentDispensingNeverGoesNegative();
        testConcurrentPaymentsNeverOverpay();
    }

    private void testConcurrentDispensingNeverGoesNegative() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            ConsultationDao consultationDao = new JdbcConsultationDao();
            PrescriptionDao prescriptionDao = new JdbcPrescriptionDao();
            MedicationDao medicationDao = new JdbcMedicationDao();
            InvoiceDao invoiceDao = new JdbcInvoiceDao();
            ActivityLogDao activityLogDao = new JdbcActivityLogDao();
            EventBus events = new EventBus();

            // Create a prescription for 100 units of Amoxicillin (stock = 50 -> only 50 available).
            // Actually prescribe 50 units and have 10 threads each try to dispense 10 units -> exactly 5 succeed.
            Session session = new Session();
            session.start(new User(4, "sara", "h", "s", "Dr. Sara",
                    Role.DOCTOR, true, LocalDateTime.now()),
                    EnumSet.of(Permission.CONSULTATION_MANAGE));
            ConsultationFacade facade = new ConsultationFacade(
                    db.tx(), consultationDao, prescriptionDao, invoiceDao, activityLogDao,
                    events, new AccessControl(session), session);

            Consultation c = new Consultation();
            c.setAppointmentId(2);
            c.setDiagnosis("Concurrency Rx test");
            Prescription rx = new Prescription();
            rx.addItem(new PrescriptionItem(0, 0, 2, "250mg", "2x", 10, "", 50));
            facade.completeVisit(c, rx);
            int rxItemId = rx.getItems().get(0).getId();

            session.start(new User(5, "pharma", "h", "s", "Omar Fathy",
                    Role.PHARMACIST, true, LocalDateTime.now()),
                    EnumSet.of(Permission.PHARMACY_MANAGE));
            PharmacyService pharmacy = new PharmacyServiceImpl(
                    db.tx(), prescriptionDao, medicationDao, invoiceDao,
                    consultationDao, activityLogDao, events, session);

            int threads = 10;
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(threads);
            AtomicInteger succeeded = new AtomicInteger();
            AtomicInteger rejected = new AtomicInteger();

            ExecutorService pool = Executors.newFixedThreadPool(threads);
            try {
                for (int i = 0; i < threads; i++) {
                    pool.submit(() -> {
                        ready.countDown();
                        try {
                            start.await();
                            pharmacy.dispense(rxItemId, 10);
                            succeeded.incrementAndGet();
                        } catch (BusinessRuleException e) {
                            rejected.incrementAndGet();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        } finally {
                            done.countDown();
                        }
                    });
                }
                ready.await(5, TimeUnit.SECONDS);
                start.countDown();
                Check.isTrue(done.await(15, TimeUnit.SECONDS), "All dispense threads must finish");
            } finally {
                pool.shutdownNow();
            }

            Medication med = db.tx().read(conn -> medicationDao.findById(conn, 2).orElseThrow());
            Check.equalTo(5, succeeded.get(), "Exactly 5 of 10 threads should dispense 10 units each");
            Check.equalTo(5, rejected.get(), "Remaining 5 threads must be rejected");
            Check.equalTo(0, med.getStockQty(), "Stock must be exactly 0, never negative");
        }
    }

    private void testConcurrentPaymentsNeverOverpay() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            InvoiceDao invoiceDao = new JdbcInvoiceDao();
            PaymentDao paymentDao = new JdbcPaymentDao();
            ServiceItemDao serviceItemDao = new JdbcServiceItemDao();
            ActivityLogDao activityLogDao = new JdbcActivityLogDao();
            EventBus events = new EventBus();

            Session session = new Session();
            session.start(new User(6, "account", "h", "s", "Mai Samy",
                    Role.ACCOUNTANT, true, LocalDateTime.now()),
                    EnumSet.of(Permission.BILLING_MANAGE));
            BillingService billing = new BillingServiceImpl(
                    db.tx(), invoiceDao, paymentDao, serviceItemDao,
                    activityLogDao, events, session);

            // Seed invoice #1 remaining balance = 46000 piasters.
            // 10 threads each try to pay the full 46000 simultaneously -> exactly 1 succeeds.
            int threads = 10;
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(threads);
            AtomicInteger succeeded = new AtomicInteger();
            AtomicInteger rejected = new AtomicInteger();

            ExecutorService pool = Executors.newFixedThreadPool(threads);
            try {
                for (int i = 0; i < threads; i++) {
                    final String token = "concurrent-tok-" + i;
                    pool.submit(() -> {
                        ready.countDown();
                        try {
                            start.await();
                            billing.recordPayment(1, 46000L, PaymentMethod.CARD, token);
                            succeeded.incrementAndGet();
                        } catch (BusinessRuleException e) {
                            rejected.incrementAndGet();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        } finally {
                            done.countDown();
                        }
                    });
                }
                ready.await(5, TimeUnit.SECONDS);
                start.countDown();
                Check.isTrue(done.await(15, TimeUnit.SECONDS), "All payment threads must finish");
            } finally {
                pool.shutdownNow();
            }

            Invoice after = billing.details(1);
            Check.equalTo(1, succeeded.get(), "Exactly 1 concurrent full payment must succeed");
            Check.equalTo(9, rejected.get(), "Remaining 9 payment attempts must be rejected");
            Check.equalTo(0L, after.getRemaining(), "Remaining balance must be exactly 0");
            Check.equalTo(InvoiceStatus.PAID, after.getStatus(), "Invoice must be PAID");
        }
    }
}
