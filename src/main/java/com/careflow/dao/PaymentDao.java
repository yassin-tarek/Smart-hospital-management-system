package com.careflow.dao;

import com.careflow.model.Payment;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public interface PaymentDao extends Dao<Payment> {
    List<Payment> findByInvoice(Connection connection, int invoiceId) throws SQLException;
    boolean existsByRequestToken(Connection connection, String requestToken) throws SQLException;
}
