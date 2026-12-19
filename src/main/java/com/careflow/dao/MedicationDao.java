package com.careflow.dao;

import com.careflow.model.Medication;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public interface MedicationDao extends Dao<Medication> {
    List<Medication> search(Connection connection, String keyword) throws SQLException;
    List<Medication> findActive(Connection connection) throws SQLException;
    List<Medication> findLowStock(Connection connection) throws SQLException;
    /** Atomic conditional stock deduction. Returns true iff enough stock existed and was decremented. */
    boolean takeStock(Connection connection, int medicationId, int quantity) throws SQLException;
    void addStock(Connection connection, int medicationId, int quantity) throws SQLException;
    void deactivate(Connection connection, int medicationId) throws SQLException;
}
