package com.careflow.dao.jdbc;

import com.careflow.dao.MedicationDao;
import com.careflow.model.Medication;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public class JdbcMedicationDao extends AbstractJdbcDao<Medication> implements MedicationDao {

    @Override
    public int insert(Connection connection, Medication m) throws SQLException {
        String sql = """
                INSERT INTO medication (name, category, stock_qty, reorder_level, unit_price, is_active)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        int id = insertAndGetId(connection, sql,
                m.getName(), m.getCategory(), m.getStockQty(),
                m.getReorderLevel(), m.getUnitPrice(), m.isActive());
        m.setId(id);
        return id;
    }

    @Override
    public void update(Connection connection, Medication m) throws SQLException {
        String sql = """
                UPDATE medication
                SET name = ?, category = ?, stock_qty = ?, reorder_level = ?,
                    unit_price = ?, is_active = ?
                WHERE id = ?
                """;
        executeUpdate(connection, sql,
                m.getName(), m.getCategory(), m.getStockQty(),
                m.getReorderLevel(), m.getUnitPrice(), m.isActive(), m.getId());
    }

    @Override
    public Optional<Medication> findById(Connection connection, int id) throws SQLException {
        return queryOne(connection, "SELECT * FROM medication WHERE id = ?", id);
    }

    @Override
    public List<Medication> findAll(Connection connection) throws SQLException {
        return queryList(connection, "SELECT * FROM medication ORDER BY name ASC");
    }

    @Override
    public List<Medication> findActive(Connection connection) throws SQLException {
        return queryList(connection,
                "SELECT * FROM medication WHERE is_active = 1 ORDER BY name ASC");
    }

    @Override
    public List<Medication> search(Connection connection, String keyword) throws SQLException {
        String pattern = "%" + keyword.trim() + "%";
        return queryList(connection,
                "SELECT * FROM medication WHERE name LIKE ? OR category LIKE ? ORDER BY name ASC",
                pattern, pattern);
    }

    @Override
    public List<Medication> findLowStock(Connection connection) throws SQLException {
        return queryList(connection,
                "SELECT * FROM medication WHERE is_active = 1 AND stock_qty <= reorder_level ORDER BY stock_qty ASC, name ASC");
    }

    @Override
    public boolean takeStock(Connection connection, int medicationId, int quantity)
            throws SQLException {
        // Atomic conditional update prevents negative stock even under concurrent writers.
        int updated = executeUpdate(connection,
                "UPDATE medication SET stock_qty = stock_qty - ? WHERE id = ? AND stock_qty >= ? AND is_active = 1",
                quantity, medicationId, quantity);
        return updated == 1;
    }

    @Override
    public void addStock(Connection connection, int medicationId, int quantity)
            throws SQLException {
        executeUpdate(connection,
                "UPDATE medication SET stock_qty = stock_qty + ? WHERE id = ?",
                quantity, medicationId);
    }

    @Override
    public void deactivate(Connection connection, int medicationId) throws SQLException {
        executeUpdate(connection,
                "UPDATE medication SET is_active = 0 WHERE id = ?", medicationId);
    }

    @Override
    protected Medication mapRow(ResultSet rs) throws SQLException {
        return new Medication(
                rs.getInt("id"),
                rs.getString("name"),
                rs.getString("category"),
                rs.getInt("stock_qty"),
                rs.getInt("reorder_level"),
                rs.getLong("unit_price"),
                rs.getInt("is_active") == 1
        );
    }
}
