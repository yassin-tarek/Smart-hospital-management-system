package com.careflow.service;

import com.careflow.model.DispenseRecord;
import com.careflow.model.Medication;
import com.careflow.model.PendingPrescriptionView;
import com.careflow.model.PrescriptionItemView;

import java.util.List;

/** Pharmacy contract implemented by PharmacyServiceImpl and guarded by PharmacyServiceProxy. */
public interface PharmacyService {
    List<PendingPrescriptionView> pending();
    List<PrescriptionItemView> itemsOf(int prescriptionId);
    DispenseRecord dispense(int prescriptionItemId, int quantity);
    void reject(int prescriptionId, String reason);
    List<Medication> allMedications();
    List<Medication> searchMedications(String keyword);
    Medication addMedication(Medication medication);
    void updateMedication(Medication medication);
    void addStock(int medicationId, int quantity);
    List<Medication> lowStock();
}
