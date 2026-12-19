package com.careflow.dao.jdbc;

import com.careflow.dao.PaymentDao;
import com.careflow.model.Payment;
import com.careflow.model.enums.PaymentMethod;
import com.careflow.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public class JdbcPaymentDao extends AbstractJdbcDao<Payment> implements PaymentDao {

    @Override
    public int insert(Connection connection, Payment p) throws SQLException {
        String sql = """
                INSERT INTO payment (invoice_id, amount, method, request_token, received_by)
                VALUES (?, ?, ?, ?, ?)
                """;
        int id = insertAndGetId(connection, sql,
                p.getInvoiceId(),
                p.getAmount(),
                p.getMethod().name(),
                p.getRequestToken(),
                p.getReceivedBy());
        p.setId(id);
        return id;
    }

    @Override
    public void update(Connection connection, Payment p) throws SQLException {
        executeUpdate(connection,
                "UPDATE payment SET amount = ?, method = ? WHERE id = ?",
                p.getAmount(), p.getMethod().name(), p.getId());
    }

    @Override
    public Optional<Payment> findById(Connection connection, int id) throws SQLException {
        return queryOne(connection, "SELECT * FROM payment WHERE id = ?", id);
    }

    @Override
    public List<Payment> findAll(Connection connection) throws SQLException {
        return queryList(connection, "SELECT * FROM payment ORDER BY id DESC");
    }

    @Override
    public List<Payment> findByInvoice(Connection connection, int invoiceId) throws SQLException {
        return queryList(connection,
                "SELECT * FROM payment WHERE invoice_id = ? ORDER BY paid_at ASC, id ASC",
                invoiceId);
    }

    @Override
    public boolean existsByRequestToken(Connection connection, String requestToken)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT 1 FROM payment WHERE request_token = ? LIMIT 1")) {
            ps.setString(1, requestToken);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    @Override
    protected Payment mapRow(ResultSet rs) throws SQLException {
        return new Payment(
                rs.getInt("id"),
                rs.getInt("invoice_id"),
                rs.getLong("amount"),
                PaymentMethod.valueOf(rs.getString("method")),
                rs.getString("request_token"),
                rs.getInt("received_by"),
                DateTimeUtil.parseDateTime(rs.getString("paid_at"))
        );
    }
}
