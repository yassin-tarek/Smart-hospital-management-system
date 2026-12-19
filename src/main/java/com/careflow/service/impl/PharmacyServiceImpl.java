package com.careflow.service.impl;

import com.careflow.dao.ActivityLogDao;
import com.careflow.dao.ConsultationDao;
import com.careflow.dao.InvoiceDao;
import com.careflow.dao.MedicationDao;
import com.careflow.dao.PrescriptionDao;
import com.careflow.database.TransactionManager;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Consultation;
import com.careflow.model.ConsultationAppointmentView;
import com.careflow.model.DispenseRecord;
import com.careflow.model.Invoice;
import com.careflow.model.InvoiceItem;
import com.careflow.model.Medication;
import com.careflow.model.PendingPrescriptionView;
import com.careflow.model.Prescription;
import com.careflow.model.PrescriptionItem;
import com.careflow.model.PrescriptionItemView;
import com.careflow.model.enums.EventType;
import com.careflow.model.enums.ItemType;
import com.careflow.model.enums.PrescriptionStatus;
import com.careflow.observer.EventBus;
import com.careflow.service.PharmacyService;
import com.careflow.service.Session;
import com.careflow.service.builder.InvoiceBuilder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Core pharmacy business rules. Authorization is handled externally by PharmacyServiceProxy.
 */
public class PharmacyServiceImpl implements PharmacyService {

    private final TransactionManager tx;
    private final PrescriptionDao prescriptionDao;
    private final MedicationDao medicationDao;
    private final InvoiceDao invoiceDao;
    private final ConsultationDao consultationDao;
    private final ActivityLogDao activityLogDao;
    private final EventBus events;
    private final Session session;

    public PharmacyServiceImpl(TransactionManager tx,
                               PrescriptionDao prescriptionDao,
                               MedicationDao medicationDao,
                               InvoiceDao invoiceDao,
                               ConsultationDao consultationDao,
                               ActivityLogDao activityLogDao,
                               EventBus events,
                               Session session) {
        this.tx = tx;
        this.prescriptionDao = prescriptionDao;
        this.medicationDao = medicationDao;
        this.invoiceDao = invoiceDao;
        this.consultationDao = consultationDao;
        this.activityLogDao = activityLogDao;
        this.events = events;
        this.session = session;
    }

    @Override
    public List<PendingPrescriptionView> pending() {
        return tx.read(prescriptionDao::findPending);
    }

    @Override
    public List<PrescriptionItemView> itemsOf(int prescriptionId) {
        if (prescriptionId <= 0) {
            throw new ValidationException("Select a valid prescription.");
        }
        return tx.read(conn -> prescriptionDao.findItemViews(conn, prescriptionId));
    }

    @Override
    public DispenseRecord dispense(int prescriptionItemId, int quantity) {
        if (prescriptionItemId <= 0) {
            throw new ValidationException("Select a valid prescription item.");
        }
        if (quantity <= 0) {
            throw new ValidationException("Quantity to dispense must be greater than zero.");
        }

        int pharmacistId = session.getCurrentUser().getId();

        DispenseRecord record = tx.write(conn -> {
            PrescriptionItem item = prescriptionDao.findItem(conn, prescriptionItemId)
                    .orElseThrow(() -> new BusinessRuleException("Prescription item not found."));

            Prescription prescription = prescriptionDao.findById(conn, item.getPrescriptionId())
                    .orElseThrow(() -> new BusinessRuleException("Prescription not found."));

            if (prescription.getStatus() == PrescriptionStatus.REJECTED) {
                throw new BusinessRuleException("Cannot dispense a rejected prescription.");
            }
            if (prescription.getStatus() == PrescriptionStatus.DISPENSED) {
                throw new BusinessRuleException("This prescription is already fully dispensed.");
            }

            int alreadyDispensed = prescriptionDao.dispensedQuantity(conn, prescriptionItemId);
            int remaining = item.getQuantity() - alreadyDispensed;
            if (quantity > remaining) {
                throw new BusinessRuleException(
                        "Cannot dispense " + quantity + " unit(s); only " + remaining + " remaining.");
            }

            Medication medication = medicationDao.findById(conn, item.getMedicationId())
                    .orElseThrow(() -> new BusinessRuleException("Medication not found."));
            if (!medication.isActive()) {
                throw new BusinessRuleException("Medication is inactive: " + medication.getName());
            }

            // Atomic conditional stock update (0 rows = insufficient stock -> rollback).
            boolean deducted = medicationDao.takeStock(conn, medication.getId(), quantity);
            if (!deducted) {
                throw new BusinessRuleException(
                        "Not enough stock for " + medication.getName() + ".");
            }

            DispenseRecord dispense = new DispenseRecord(
                    0, prescriptionItemId, pharmacistId, quantity, LocalDateTime.now());
            int dispenseId = prescriptionDao.insertDispense(conn, dispense);

            // Charge medication on the visit's invoice (create one if missing).
            Consultation consultation = consultationDao
                    .findById(conn, prescription.getConsultationId())
                    .orElseThrow(() -> new BusinessRuleException("Consultation not found."));
            int appointmentId = consultation.getAppointmentId();
            Optional<Invoice> existingInv = invoiceDao.findByAppointment(conn, appointmentId);
            int invoiceId;
            if (existingInv.isPresent()) {
                invoiceId = existingInv.get().getId();
            } else {
                ConsultationAppointmentView appt = consultationDao
                        .findAppointmentSummary(conn, appointmentId)
                        .orElseThrow(() -> new BusinessRuleException("Appointment not found."));
                Invoice created = new InvoiceBuilder()
                        .forPatient(appt.patientId())
                        .forAppointment(appointmentId)
                        .createdBy(pharmacistId)
                        .build();
                invoiceId = invoiceDao.insert(conn, created);
            }

            InvoiceItem medLine = new InvoiceItem(
                    0, invoiceId, ItemType.MEDICATION,
                    medication.getName(), quantity, medication.getUnitPrice(), dispenseId);
            invoiceDao.insertItem(conn, medLine);

            // Update prescription status (PARTIAL vs DISPENSED).
            boolean allDone = true;
            for (PrescriptionItem pi : prescriptionDao.findItemsByPrescription(conn, prescription.getId())) {
                int disp = prescriptionDao.dispensedQuantity(conn, pi.getId());
                if (disp < pi.getQuantity()) {
                    allDone = false;
                    break;
                }
            }
            prescriptionDao.updateStatus(conn, prescription.getId(),
                    allDone ? PrescriptionStatus.DISPENSED : PrescriptionStatus.PARTIAL, null);

            activityLogDao.log(conn, pharmacistId, "DISPENSE",
                    medication.getName() + " x" + quantity + " (Rx #" + prescription.getId() + ")");

            return dispense;
        });

        events.publish(EventType.STOCK);
        events.publish(EventType.INVOICE);
        return record;
    }

    @Override
    public void reject(int prescriptionId, String reason) {
        if (prescriptionId <= 0) {
            throw new ValidationException("Select a valid prescription.");
        }
        if (reason == null || reason.isBlank()) {
            throw new ValidationException("Enter a reason for rejecting this prescription.");
        }
        int pharmacistId = session.getCurrentUser().getId();

        tx.write(conn -> {
            Prescription prescription = prescriptionDao.findById(conn, prescriptionId)
                    .orElseThrow(() -> new BusinessRuleException("Prescription not found."));
            if (prescription.getStatus() == PrescriptionStatus.DISPENSED) {
                throw new BusinessRuleException("Cannot reject a dispensed prescription.");
            }
            if (prescription.getStatus() == PrescriptionStatus.PARTIAL) {
                throw new BusinessRuleException(
                        "Cannot reject a partially dispensed prescription.");
            }
            if (prescription.getStatus() == PrescriptionStatus.REJECTED) {
                throw new BusinessRuleException("This prescription is already rejected.");
            }

            prescriptionDao.updateStatus(conn, prescriptionId,
                    PrescriptionStatus.REJECTED, reason.trim());
            activityLogDao.log(conn, pharmacistId, "RX_REJECTED",
                    "Rx #" + prescriptionId + ": " + reason.trim());
            return null;
        });

        events.publish(EventType.STOCK);
    }

    @Override
    public List<Medication> allMedications() {
        return tx.read(medicationDao::findAll);
    }

    @Override
    public List<Medication> searchMedications(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return allMedications();
        }
        return tx.read(conn -> medicationDao.search(conn, keyword));
    }

    @Override
    public Medication addMedication(Medication medication) {
        validateMedication(medication);
        int pharmacistId = session.getCurrentUser().getId();

        Medication created = tx.write(conn -> {
            medication.setName(medication.getName().trim());
            medication.setCategory(medication.getCategory().trim());
            medication.setActive(true);
            medicationDao.insert(conn, medication);
            activityLogDao.log(conn, pharmacistId, "MED_ADDED",
                    medication.getName() + " (qty " + medication.getStockQty() + ")");
            return medication;
        });

        events.publish(EventType.STOCK);
        return created;
    }

    @Override
    public void updateMedication(Medication medication) {
        if (medication == null || medication.getId() <= 0) {
            throw new ValidationException("Select a valid medication.");
        }
        validateMedication(medication);

        tx.write(conn -> {
            medication.setName(medication.getName().trim());
            medication.setCategory(medication.getCategory().trim());
            medicationDao.update(conn, medication);
            return null;
        });

        events.publish(EventType.STOCK);
    }

    @Override
    public void addStock(int medicationId, int quantity) {
        if (medicationId <= 0) {
            throw new ValidationException("Select a valid medication.");
        }
        if (quantity <= 0) {
            throw new ValidationException("Stock quantity to add must be positive.");
        }
        int pharmacistId = session.getCurrentUser().getId();

        tx.write(conn -> {
            Medication med = medicationDao.findById(conn, medicationId)
                    .orElseThrow(() -> new BusinessRuleException("Medication not found."));
            medicationDao.addStock(conn, medicationId, quantity);
            activityLogDao.log(conn, pharmacistId, "STOCK_ADDED",
                    med.getName() + " +" + quantity);
            return null;
        });

        events.publish(EventType.STOCK);
    }

    @Override
    public List<Medication> lowStock() {
        return tx.read(medicationDao::findLowStock);
    }

    private static void validateMedication(Medication m) {
        if (m == null) {
            throw new ValidationException("Medication details are required.");
        }
        if (m.getName() == null || m.getName().isBlank()) {
            throw new ValidationException("Medication name is required.");
        }
        if (m.getCategory() == null || m.getCategory().isBlank()) {
            throw new ValidationException("Medication category is required.");
        }
        if (m.getStockQty() < 0) {
            throw new ValidationException("Stock quantity cannot be negative.");
        }
        if (m.getReorderLevel() < 0) {
            throw new ValidationException("Reorder level cannot be negative.");
        }
        if (m.getUnitPrice() < 0) {
            throw new ValidationException("Unit price cannot be negative.");
        }
    }
}
