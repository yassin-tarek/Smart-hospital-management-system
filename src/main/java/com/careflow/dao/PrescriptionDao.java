package com.careflow.dao;

import com.careflow.model.DispenseRecord;
import com.careflow.model.PendingPrescriptionView;
import com.careflow.model.Prescription;
import com.careflow.model.PrescriptionItem;
import com.careflow.model.PrescriptionItemView;
import com.careflow.model.enums.PrescriptionStatus;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public interface PrescriptionDao extends Dao<Prescription> {
    Optional<Prescription> findByConsultation(Connection connection, int consultationId) throws SQLException;
    List<PendingPrescriptionView> findPending(Connection connection) throws SQLException;
    int insertItem(Connection connection, PrescriptionItem item) throws SQLException;
    List<PrescriptionItem> findItemsByPrescription(Connection connection, int prescriptionId) throws SQLException;
    List<PrescriptionItemView> findItemViews(Connection connection, int prescriptionId) throws SQLException;
    Optional<PrescriptionItem> findItem(Connection connection, int itemId) throws SQLException;
    int insertDispense(Connection connection, DispenseRecord record) throws SQLException;
    int dispensedQuantity(Connection connection, int prescriptionItemId) throws SQLException;
    void updateStatus(Connection connection, int prescriptionId, PrescriptionStatus status, String rejectionReason) throws SQLException;
}
