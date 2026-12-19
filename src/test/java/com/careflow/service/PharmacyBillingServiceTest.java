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
import com.careflow.exception.UnauthorizedException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Consultation;
import com.careflow.model.Invoice;
import com.careflow.model.Medication;
import com.careflow.model.Prescription;
import com.careflow.model.PrescriptionItem;
import com.careflow.model.User;
import com.careflow.model.enums.InvoiceStatus;
import com.careflow.model.enums.PaymentMethod;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.PrescriptionStatus;
import com.careflow.model.enums.Role;
import com.careflow.observer.EventBus;
import com.careflow.service.builder.InvoiceBuilder;
import com.careflow.service.impl.BillingServiceImpl;
import com.careflow.service.impl.PharmacyServiceImpl;
import com.careflow.service.proxy.BillingServiceProxy;
import com.careflow.service.proxy.PharmacyServiceProxy;
import com.careflow.util.Money;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

/**
 * Phase 7 verification:
 * - Partial & full dispensing updates stock, prescription status, and invoice lines.
 * - Rejecting prescription works only while PENDING.
 * - InvoiceBuilder validates inputs and computes exact piaster totals.
 * - Payments enforce no overpayment and idempotency token.
 * - Authorization proxies block unauthorized roles.
 */
public class PharmacyBillingServiceTest implements TestCase {

    @Override
    public String name() {
        return "Pharmacy & Billing (Phase 7)";
    }

    @Override
    public void run() throws Exception {
        testMoneyHelpers();
        testPartialAndFullDispensingAndBilling();
        testPaymentsDiscountsAndIdempotency();
        testProxiesEnforcePermissions();
    }

    private void testMoneyHelpers() {
        Check.equalTo(50000L, Money.parse("500"), "500 EGP -> 50000 piasters");
        Check.equalTo(12550L, Money.parse("125.50"), "125.50 EGP -> 12550 piasters");
        Check.equalTo("EGP 910.00", Money.format(91000L), "Formatting must match EGP currency");
        Check.expectThrows(IllegalArgumentException.class,
                () -> Money.parse("12.345"), "More than 2 decimal places must fail");
    }

    private void testPartialAndFullDispensingAndBilling() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            ConsultationDao consultationDao = new JdbcConsultationDao();
            PrescriptionDao prescriptionDao = new JdbcPrescriptionDao();
            MedicationDao medicationDao = new JdbcMedicationDao();
            InvoiceDao invoiceDao = new JdbcInvoiceDao();
            ActivityLogDao activityLogDao = new JdbcActivityLogDao();
            EventBus events = new EventBus();

            // Create a completed visit + pending prescription (Amoxicillin id=2, stock=50, price=2400).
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
            c.setDiagnosis("Bacterial infection");
            Prescription rx = new Prescription();
            rx.addItem(new PrescriptionItem(0, 0, 2, "250mg", "3x/day", 7, "", 20));
            int invoiceId = facade.completeVisit(c, rx);
            int rxItemId = rx.getItems().get(0).getId();

            // Switch to pharmacist
            session.start(new User(5, "pharma", "h", "s", "Omar Fathy",
                    Role.PHARMACIST, true, LocalDateTime.now()),
                    EnumSet.of(Permission.PHARMACY_MANAGE));

            PharmacyService pharmacy = new PharmacyServiceProxy(
                    new PharmacyServiceImpl(db.tx(), prescriptionDao, medicationDao,
                            invoiceDao, consultationDao, activityLogDao, events, session),
                    access);

            // Partial dispense: 8 of 20
            pharmacy.dispense(rxItemId, 8);
            Medication afterPartial = db.tx().read(conn -> medicationDao.findById(conn, 2).orElseThrow());
            Check.equalTo(42, afterPartial.getStockQty(), "Stock must drop from 50 to 42");

            Prescription rxPartial = db.tx().read(conn -> prescriptionDao.findById(conn, rx.getId()).orElseThrow());
            Check.equalTo(PrescriptionStatus.PARTIAL, rxPartial.getStatus(),
                    "Prescription must move to PARTIAL");

            // Cannot reject once partially dispensed
            Check.expectThrows(BusinessRuleException.class,
                    () -> pharmacy.reject(rx.getId(), "Out of stock"),
                    "Partially dispensed prescription cannot be rejected");

            // Remaining is 12; attempting 15 must fail
            Check.expectThrows(BusinessRuleException.class,
                    () -> pharmacy.dispense(rxItemId, 15),
                    "Over-dispensing must be rejected");

            // Complete dispense: 12 of 20
            pharmacy.dispense(rxItemId, 12);
            Prescription rxDone = db.tx().read(conn -> prescriptionDao.findById(conn, rx.getId()).orElseThrow());
            Check.equalTo(PrescriptionStatus.DISPENSED, rxDone.getStatus(),
                    "Prescription must move to DISPENSED");

            // Verify medication charges were added to visit invoice (40000 fee + 20 * 2400 = 88000)
            Invoice inv = db.tx().read(conn -> invoiceDao.findById(conn, invoiceId).orElseThrow());
            Check.equalTo(88000L, inv.getSubtotal(),
                    "Invoice subtotal must include consultation fee + dispensed medications");
        }
    }

    private void testPaymentsDiscountsAndIdempotency() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            InvoiceDao invoiceDao = new JdbcInvoiceDao();
            PaymentDao paymentDao = new JdbcPaymentDao();
            ServiceItemDao serviceItemDao = new JdbcServiceItemDao();
            ActivityLogDao activityLogDao = new JdbcActivityLogDao();
            EventBus events = new EventBus();

            Session session = new Session();
            session.start(new User(6, "account", "h", "s", "Mai Samy",
                    Role.ACCOUNTANT, true, LocalDateTime.now()),
                    EnumSet.of(Permission.BILLING_MANAGE, Permission.REPORT_VIEW));
            AccessControl access = new AccessControl(session);

            BillingService billing = new BillingServiceProxy(
                    new BillingServiceImpl(db.tx(), invoiceDao, paymentDao,
                            serviceItemDao, activityLogDao, events, session),
                    access);

            // Seed invoice #1: subtotal 91000, discount 5000, total 86000, paid 40000, remaining 46000
            Invoice seedInv = billing.details(1);
            Check.equalTo(91000L, seedInv.getSubtotal(), "Seed invoice subtotal");
            Check.equalTo(86000L, seedInv.getTotal(), "Seed invoice total");
            Check.equalTo(46000L, seedInv.getRemaining(), "Seed invoice remaining");
            Check.equalTo(InvoiceStatus.PARTIALLY_PAID, seedInv.getStatus(), "Seed invoice status");

            // Overpayment rejected
            Check.expectThrows(BusinessRuleException.class,
                    () -> billing.recordPayment(1, 50000L, PaymentMethod.CARD, "tok-over"),
                    "Overpayment must be rejected");

            // Partial payment succeeds
            billing.recordPayment(1, 20000L, PaymentMethod.CARD, "tok-dup");

            // Duplicate requestToken rejected (double-click protection)
            Check.expectThrows(BusinessRuleException.class,
                    () -> billing.recordPayment(1, 1000L, PaymentMethod.CASH, "tok-dup"),
                    "Duplicate payment requestToken must be rejected");

            // Final payment settles invoice
            billing.recordPayment(1, 26000L, PaymentMethod.INSURANCE, "tok-final");
            Check.equalTo(InvoiceStatus.PAID, billing.details(1).getStatus(),
                    "Invoice must be PAID when remaining reaches 0");

            // InvoiceBuilder rejects discount > subtotal
            Check.expectThrows(ValidationException.class,
                    () -> new InvoiceBuilder().forPatient(1).createdBy(6)
                            .addConsultationFee(10000L).discount(20000L).build(),
                    "Discount exceeding subtotal must fail");
        }
    }

    private void testProxiesEnforcePermissions() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            Session session = new Session();
            session.start(new User(2, "recep", "h", "s", "Hana Adel",
                    Role.RECEPTIONIST, true, LocalDateTime.now()),
                    EnumSet.of(Permission.PATIENT_MANAGE));
            AccessControl access = new AccessControl(session);

            PharmacyService pharmacy = new PharmacyServiceProxy(
                    new PharmacyServiceImpl(db.tx(), new JdbcPrescriptionDao(), new JdbcMedicationDao(),
                            new JdbcInvoiceDao(), new JdbcConsultationDao(), new JdbcActivityLogDao(),
                            new EventBus(), session),
                    access);
            BillingService billing = new BillingServiceProxy(
                    new BillingServiceImpl(db.tx(), new JdbcInvoiceDao(), new JdbcPaymentDao(),
                            new JdbcServiceItemDao(), new JdbcActivityLogDao(), new EventBus(), session),
                    access);

            Check.expectThrows(UnauthorizedException.class,
                    pharmacy::pending, "Receptionist must not access pharmacy");
            Check.expectThrows(UnauthorizedException.class,
                    billing::allInvoices, "Receptionist must not access billing");
            Check.expectThrows(UnauthorizedException.class,
                    () -> billing.createInvoice(1, null, List.of(), 1000L, 0L),
                    "Receptionist must not create invoices");
        }
    }
}
