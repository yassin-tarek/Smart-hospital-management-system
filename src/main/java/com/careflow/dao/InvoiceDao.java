package com.careflow.dao;

import com.careflow.model.Invoice;
import com.careflow.model.InvoiceBalance;
import com.careflow.model.InvoiceItem;
import com.careflow.model.InvoiceSummaryView;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public interface InvoiceDao extends Dao<Invoice> {
    int insertItem(Connection connection, InvoiceItem item) throws SQLException;
    List<InvoiceItem> findItemsByInvoice(Connection connection, int invoiceId) throws SQLException;
    Optional<Invoice> findByAppointment(Connection connection, int appointmentId) throws SQLException;
    List<Invoice> findByPatient(Connection connection, int patientId) throws SQLException;
    Optional<InvoiceBalance> findBalance(Connection connection, int invoiceId) throws SQLException;
    List<InvoiceSummaryView> findAllSummaries(Connection connection) throws SQLException;
    List<InvoiceSummaryView> findOutstanding(Connection connection) throws SQLException;
    void updateDiscount(Connection connection, int invoiceId, long discount) throws SQLException;
}
