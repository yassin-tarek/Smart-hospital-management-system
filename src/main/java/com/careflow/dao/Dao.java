package com.careflow.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Generic DAO contract where every method accepts a caller-owned Connection
 * so multiple DAOs can participate in the same transaction.
 */
public interface Dao<T> {
    int insert(Connection connection, T entity) throws SQLException;
    void update(Connection connection, T entity) throws SQLException;
    Optional<T> findById(Connection connection, int id) throws SQLException;
    List<T> findAll(Connection connection) throws SQLException;
}
