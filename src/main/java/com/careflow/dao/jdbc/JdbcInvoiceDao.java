package com.careflow.dao.jdbc;

import com.careflow.dao.InvoiceDao;
import com.careflow.model.Invoice;
import com.careflow.model.InvoiceBalance;
import com.careflow.model.InvoiceItem;
import com.careflow.model.InvoiceSummaryView;
import com.careflow.model.enums.InvoiceStatus;
import com.careflow.model.enums.ItemType;
import com.careflow.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcInvoiceDao extends AbstractJdbcDao<Invoice> implements InvoiceDao {

    @Override
    public int insert(Connection connection, Invoice invoice) throws SQLException {
        int id = insertAndGetId(connection,
                "INSERT INTO invoice (patient_id, appointment_id, discount, created_by) VALUES (?, ?, ?, ?)",
                invoice.getPatientId(),
                invoice.getAppointmentId(),
                invoice.getDiscount(),
                invoice.getCreatedBy());
        invoice.setId(id);
        return id;
    }

    @Override
    public void update(Connection connection, Invoice invoice) throws SQLException {
        executeUpdate(connection,
                "UPDATE invoice SET discount = ? WHERE id = ?",
                invoice.getDiscount(), invoice.getId());
    }

    @Override
    public Optional<Invoice> findById(Connection connection, int id) throws SQLException {
        Optional<Invoice> found = queryOne(connection, "SELECT * FROM invoice WHERE id = ?", id);
        if (found.isPresent()) {
            Invoice inv = found.get();
            inv.setItems(findItemsByInvoice(connection, inv.getId()));
        }
        return found;
    }

    @Override
    public List<Invoice> findAll(Connection connection) throws SQLException {
        return queryList(connection, "SELECT * FROM invoice ORDER BY id DESC");
    }

    @Override
    public int insertItem(Connection connection, InvoiceItem item) throws SQLException {
        String sql = """
                INSERT INTO invoice_item (
                    invoice_id, item_type, description, quantity, unit_price, dispense_id
                ) VALUES (?, ?, ?, ?, ?, ?)
                """;
        int id = insertAndGetId(connection, sql,
                item.getInvoiceId(),
                item.getType().name(),
                item.getDescription(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getDispenseId());
        item.setId(id);
        return id;
    }

    @Override
    public List<InvoiceItem> findItemsByInvoice(Connection connection, int invoiceId)
            throws SQLException {
        List<InvoiceItem> items = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM invoice_item WHERE invoice_id = ? ORDER BY id")) {
            ps.setInt(1, invoiceId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(new InvoiceItem(
                            rs.getInt("id"),
                            rs.getInt("invoice_id"),
                            ItemType.valueOf(rs.getString("item_type")),
                            rs.getString("description"),
                            rs.getInt("quantity"),
                            rs.getLong("unit_price"),
                            getNullableInt(rs, "dispense_id")
                    ));
                }
            }
        }
        return items;
    }

    @Override
    public Optional<Invoice> findByAppointment(Connection connection, int appointmentId)
            throws SQLException {
        Optional<Invoice> found = queryOne(connection,
                "SELECT * FROM invoice WHERE appointment_id = ?", appointmentId);
        if (found.isPresent()) {
            Invoice inv = found.get();
            inv.setItems(findItemsByInvoice(connection, inv.getId()));
        }
        return found;
    }

    @Override
    public List<Invoice> findByPatient(Connection connection, int patientId) throws SQLException {
        List<Invoice> list = queryList(connection,
                "SELECT * FROM invoice WHERE patient_id = ? ORDER BY id DESC", patientId);
        for (Invoice inv : list) {
            inv.setItems(findItemsByInvoice(connection, inv.getId()));
        }
        return list;
    }

    @Override
    public Optional<InvoiceBalance> findBalance(Connection connection, int invoiceId)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM invoice_balance WHERE invoice_id = ?")) {
            ps.setInt(1, invoiceId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new InvoiceBalance(
                            rs.getInt("invoice_id"),
                            rs.getInt("patient_id"),
                            rs.getLong("subtotal"),
                            rs.getLong("discount"),
                            rs.getLong("total"),
                            rs.getLong("paid"),
                            rs.getLong("remaining"),
                            InvoiceStatus.valueOf(rs.getString("status"))
                    ));
                }
                return Optional.empty();
            }
        }
    }

    @Override
    public List<InvoiceSummaryView> findAllSummaries(Connection connection) throws SQLException {
        return querySummaries(connection, "");
    }

    @Override
    public List<InvoiceSummaryView> findOutstanding(Connection connection) throws SQLException {
        return querySummaries(connection, "WHERE b.remaining > 0");
    }

    private List<InvoiceSummaryView> querySummaries(Connection connection, String whereClause)
            throws SQLException {
        String sql = """
                SELECT b.invoice_id,
                       b.patient_id,
                       p.full_name AS patient_name,
                       i.appointment_id,
                       b.subtotal,
                       b.discount,
                       b.total,
                       b.paid,
                       b.remaining,
                       b.status,
                       i.created_at
                FROM invoice_balance b
                JOIN invoice i ON i.id = b.invoice_id
                JOIN patient p ON p.id = b.patient_id
                """ + whereClause + " ORDER BY b.invoice_id DESC";
        List<InvoiceSummaryView> rows = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int id = rs.getInt("invoice_id");
                String createdAtRaw = rs.getString("created_at");
                LocalDateTime dt = DateTimeUtil.parseDateTime(createdAtRaw);
                int year = dt != null ? dt.getYear() : LocalDateTime.now().getYear();
                String number = String.format("INV-%d-%04d", year, id);
                rows.add(new InvoiceSummaryView(
                        id,
                        number,
                        rs.getInt("patient_id"),
                        rs.getString("patient_name"),
                        getNullableInt(rs, "appointment_id"),
                        rs.getLong("subtotal"),
                        rs.getLong("discount"),
                        rs.getLong("total"),
                        rs.getLong("paid"),
                        rs.getLong("remaining"),
                        InvoiceStatus.valueOf(rs.getString("status")),
                        createdAtRaw
                ));
            }
        }
        return rows;
    }

    @Override
    public void updateDiscount(Connection connection, int invoiceId, long discount)
            throws SQLException {
        executeUpdate(connection,
                "UPDATE invoice SET discount = ? WHERE id = ?", discount, invoiceId);
    }

    @Override
    protected Invoice mapRow(ResultSet rs) throws SQLException {
        return new Invoice(
                rs.getInt("id"),
                rs.getInt("patient_id"),
                getNullableInt(rs, "appointment_id"),
                rs.getLong("discount"),
                rs.getInt("created_by"),
                DateTimeUtil.parseDateTime(rs.getString("created_at")),
                new ArrayList<>(),
                new ArrayList<>()
        );
    }
}
