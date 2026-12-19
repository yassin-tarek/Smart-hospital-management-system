package com.careflow.database;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * One unit of database work. TransactionManager opens the connection,
 * runs this, then commits or rolls back.
 *
 * For work that returns nothing, finish the lambda with "return null;".
 */
@FunctionalInterface
public interface SqlWork<T> {

    T execute(Connection connection) throws SQLException;
}
