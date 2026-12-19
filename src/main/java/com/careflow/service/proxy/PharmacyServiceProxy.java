package com.careflow.service.proxy;

import com.careflow.model.DispenseRecord;
import com.careflow.model.Medication;
import com.careflow.model.PendingPrescriptionView;
import com.careflow.model.PrescriptionItemView;
import com.careflow.model.enums.Permission;
import com.careflow.service.AccessControl;
import com.careflow.service.PharmacyService;

import java.util.List;

/**
 * Proxy pattern: enforces PHARMACY_MANAGE permission before delegating to PharmacyService.
 * Keeps authorization concerns out of PharmacyServiceImpl.
 */
public class PharmacyServiceProxy implements PharmacyService {

    private final PharmacyService delegate;
    private final AccessControl access;

    public PharmacyServiceProxy(PharmacyService delegate, AccessControl access) {
        this.delegate = delegate;
        this.access = access;
    }

    @Override
    public List<PendingPrescriptionView> pending() {
        access.require(Permission.PHARMACY_MANAGE);
        return delegate.pending();
    }

    @Override
    public List<PrescriptionItemView> itemsOf(int prescriptionId) {
        access.require(Permission.PHARMACY_MANAGE);
        return delegate.itemsOf(prescriptionId);
    }

    @Override
    public DispenseRecord dispense(int prescriptionItemId, int quantity) {
        access.require(Permission.PHARMACY_MANAGE);
        return delegate.dispense(prescriptionItemId, quantity);
    }

    @Override
    public void reject(int prescriptionId, String reason) {
        access.require(Permission.PHARMACY_MANAGE);
        delegate.reject(prescriptionId, reason);
    }

    @Override
    public List<Medication> allMedications() {
        access.require(Permission.PHARMACY_MANAGE);
        return delegate.allMedications();
    }

    @Override
    public List<Medication> searchMedications(String keyword) {
        access.require(Permission.PHARMACY_MANAGE);
        return delegate.searchMedications(keyword);
    }

    @Override
    public Medication addMedication(Medication medication) {
        access.require(Permission.PHARMACY_MANAGE);
        return delegate.addMedication(medication);
    }

    @Override
    public void updateMedication(Medication medication) {
        access.require(Permission.PHARMACY_MANAGE);
        delegate.updateMedication(medication);
    }

    @Override
    public void addStock(int medicationId, int quantity) {
        access.require(Permission.PHARMACY_MANAGE);
        delegate.addStock(medicationId, quantity);
    }

    @Override
    public List<Medication> lowStock() {
        access.require(Permission.PHARMACY_MANAGE);
        return delegate.lowStock();
    }
}
