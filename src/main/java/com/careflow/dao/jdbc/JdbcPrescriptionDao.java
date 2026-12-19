package com.careflow.dao.jdbc;

import com.careflow.dao.PrescriptionDao;
import com.careflow.model.DispenseRecord;
import com.careflow.model.PendingPrescriptionView;
import com.careflow.model.Prescription;
import com.careflow.model.PrescriptionItem;
import com.careflow.model.PrescriptionItemView;
import com.careflow.model.enums.PrescriptionStatus;
import com.careflow.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcPrescriptionDao extends AbstractJdbcDao<Prescription> implements PrescriptionDao {

    @Override
    public int insert(Connection connection, Prescription p) throws SQLException {
        int id = insertAndGetId(connection,
                "INSERT INTO prescription (consultation_id, status, rejection_reason) VALUES (?, ?, ?)",
                p.getConsultationId(),
                p.getStatus().name(),
                p.getRejectionReason());
        p.setId(id);
        return id;
    }

    @Override
    public void update(Connection connection, Prescription p) throws SQLException {
        executeUpdate(connection,
                "UPDATE prescription SET status = ?, rejection_reason = ? WHERE id = ?",
                p.getStatus().name(), p.getRejectionReason(), p.getId());
    }

    @Override
    public Optional<Prescription> findById(Connection connection, int id) throws SQLException {
        Optional<Prescription> found = queryOne(connection,
                "SELECT * FROM prescription WHERE id = ?", id);
        if (found.isPresent()) {
            Prescription p = found.get();
            p.setItems(findItemsByPrescription(connection, p.getId()));
        }
        return found;
    }

    @Override
    public List<Prescription> findAll(Connection connection) throws SQLException {
        List<Prescription> list = queryList(connection,
                "SELECT * FROM prescription ORDER BY id DESC");
        for (Prescription p : list) {
            p.setItems(findItemsByPrescription(connection, p.getId()));
        }
        return list;
    }

    @Override
    public Optional<Prescription> findByConsultation(Connection connection, int consultationId)
            throws SQLException {
        Optional<Prescription> found = queryOne(connection,
                "SELECT * FROM prescription WHERE consultation_id = ?", consultationId);
        if (found.isPresent()) {
            Prescription p = found.get();
            p.setItems(findItemsByPrescription(connection, p.getId()));
        }
        return found;
    }

    @Override
    public List<PendingPrescriptionView> findPending(Connection connection) throws SQLException {
        String sql = """
                SELECT pr.id AS prescription_id,
                       pr.consultation_id,
                       a.id AS appointment_id,
                       p.full_name AS patient_name,
                       u.full_name AS doctor_name,
                       pr.status,
                       pr.created_at
                FROM prescription pr
                JOIN consultation c ON c.id = pr.consultation_id
                JOIN appointment a ON a.id = c.appointment_id
                JOIN patient p ON p.id = a.patient_id
                JOIN doctor d ON d.id = a.doctor_id
                JOIN app_user u ON u.id = d.user_id
                WHERE pr.status IN ('PENDING', 'PARTIAL')
                ORDER BY pr.id ASC
                """;
        List<PendingPrescriptionView> rows = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(new PendingPrescriptionView(
                        rs.getInt("prescription_id"),
                        rs.getInt("consultation_id"),
                        rs.getInt("appointment_id"),
                        rs.getString("patient_name"),
                        rs.getString("doctor_name"),
                        PrescriptionStatus.valueOf(rs.getString("status")),
                        rs.getString("created_at")
                ));
            }
        }
        return rows;
    }

    @Override
    public int insertItem(Connection connection, PrescriptionItem item) throws SQLException {
        String sql = """
                INSERT INTO prescription_item (
                    prescription_id, medication_id, dosage, frequency,
                    duration_days, instructions, quantity
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        int id = insertAndGetId(connection, sql,
                item.getPrescriptionId(),
                item.getMedicationId(),
                item.getDosage(),
                item.getFrequency(),
                item.getDurationDays(),
                item.getInstructions(),
                item.getQuantity());
        item.setId(id);
        return id;
    }

    @Override
    public List<PrescriptionItem> findItemsByPrescription(Connection connection, int prescriptionId)
            throws SQLException {
        List<PrescriptionItem> items = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM prescription_item WHERE prescription_id = ? ORDER BY id")) {
            ps.setInt(1, prescriptionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(mapItem(rs));
                }
            }
        }
        return items;
    }

    @Override
    public List<PrescriptionItemView> findItemViews(Connection connection, int prescriptionId)
            throws SQLException {
        String sql = """
                SELECT pi.id AS item_id,
                       pi.prescription_id,
                       pi.medication_id,
                       m.name AS medication_name,
                       pi.dosage,
                       pi.frequency,
                       pi.duration_days,
                       pi.instructions,
                       pi.quantity AS prescribed_qty,
                       COALESCE((
                           SELECT SUM(dr.quantity)
                           FROM dispense_record dr
                           WHERE dr.prescription_item_id = pi.id
                       ), 0) AS dispensed_qty,
                       m.stock_qty,
                       m.unit_price
                FROM prescription_item pi
                JOIN medication m ON m.id = pi.medication_id
                WHERE pi.prescription_id = ?
                ORDER BY pi.id
                """;
        List<PrescriptionItemView> rows = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, prescriptionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new PrescriptionItemView(
                            rs.getInt("item_id"),
                            rs.getInt("prescription_id"),
                            rs.getInt("medication_id"),
                            rs.getString("medication_name"),
                            rs.getString("dosage"),
                            rs.getString("frequency"),
                            rs.getInt("duration_days"),
                            rs.getString("instructions"),
                            rs.getInt("prescribed_qty"),
                            rs.getInt("dispensed_qty"),
                            rs.getInt("stock_qty"),
                            rs.getLong("unit_price")
                    ));
                }
            }
        }
        return rows;
    }

    @Override
    public Optional<PrescriptionItem> findItem(Connection connection, int itemId)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM prescription_item WHERE id = ?")) {
            ps.setInt(1, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapItem(rs));
                }
                return Optional.empty();
            }
        }
    }

    @Override
    public int insertDispense(Connection connection, DispenseRecord record) throws SQLException {
        int id = insertAndGetId(connection,
                "INSERT INTO dispense_record (prescription_item_id, pharmacist_id, quantity) VALUES (?, ?, ?)",
                record.getPrescriptionItemId(),
                record.getPharmacistId(),
                record.getQuantity());
        record.setId(id);
        return id;
    }

    @Override
    public int dispensedQuantity(Connection connection, int prescriptionItemId)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT COALESCE(SUM(quantity), 0) FROM dispense_record WHERE prescription_item_id = ?")) {
            ps.setInt(1, prescriptionItemId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    @Override
    public void updateStatus(Connection connection, int prescriptionId,
                             PrescriptionStatus status, String rejectionReason) throws SQLException {
        executeUpdate(connection,
                "UPDATE prescription SET status = ?, rejection_reason = ? WHERE id = ?",
                status.name(), rejectionReason, prescriptionId);
    }

    @Override
    protected Prescription mapRow(ResultSet rs) throws SQLException {
        return new Prescription(
                rs.getInt("id"),
                rs.getInt("consultation_id"),
                PrescriptionStatus.valueOf(rs.getString("status")),
                rs.getString("rejection_reason"),
                DateTimeUtil.parseDateTime(rs.getString("created_at")),
                new ArrayList<>()
        );
    }

    private static PrescriptionItem mapItem(ResultSet rs) throws SQLException {
        return new PrescriptionItem(
                rs.getInt("id"),
                rs.getInt("prescription_id"),
                rs.getInt("medication_id"),
                rs.getString("dosage"),
                rs.getString("frequency"),
                rs.getInt("duration_days"),
                rs.getString("instructions"),
                rs.getInt("quantity")
        );
    }
}
