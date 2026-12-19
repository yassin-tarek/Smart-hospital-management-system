package com.careflow.database;

import com.careflow.exception.DataAccessException;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Runs database work safely.
 *
 *   write(work)  one transaction: commit when the work succeeds,
 *                rollback when it throws anything.
 *   read(work)   one connection, no transaction, no lock.
 *
 * Writes inside one application wait in line on a fair lock. If a second
 * copy of the application opens the same file, SQLite itself still protects
 * the data (BEGIN IMMEDIATE plus the busy timeout set in DatabaseConnection).
 *
 * Create ONE TransactionManager in AppContext and give it to every service.
 * Two instances would have two separate locks.
 */
public class TransactionManager {

    private final ReentrantLock writeLock = new ReentrantLock(true);

    public <T> T write(SqlWork<T> work) {

        if (writeLock.isHeldByCurrentThread()) {
            throw new IllegalStateException(
                    "write() was called inside another write(). "
                            + "Pass the existing Connection to the DAOs instead.");
        }

        writeLock.lock();
        try (Connection connection = DatabaseConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                T result = work.execute(connection);
                connection.commit();
                return result;

            } catch (Throwable error) {
                rollbackQuietly(connection, error);
                throw translate(error);
            }

        } catch (SQLException e) {
            // Opening or closing the connection failed.
            throw new DataAccessException(
                    "Could not access the database.", e);
        } finally {
            writeLock.unlock();
        }
    }

    public <T> T read(SqlWork<T> work) {

        try (Connection connection = DatabaseConnection.getConnection()) {
            return work.execute(connection);

        } catch (SQLException e) {
            throw new DataAccessException(
                    "Could not read from the database.", e);
        }
    }

    /**
     * True when the error is a broken UNIQUE, CHECK, FOREIGN KEY or trigger
     * rule. Services use it to turn "the index said no" into a friendly
     * BusinessRuleException such as "Slot just taken".
     */
    public static boolean isConstraintViolation(Throwable error) {

        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql) {
                String message = String.valueOf(sql.getMessage());
                // SQLITE_CONSTRAINT is result code 19; extended codes keep it
                // in the lowest byte (for example 2067 = UNIQUE).
                if ((sql.getErrorCode() & 0xFF) == 19
                        || message.contains("SQLITE_CONSTRAINT")) {
                    return true;
                }
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    // Our own exceptions and runtime exceptions pass through unchanged.
    // Only SQLException is wrapped, so upper layers never see JDBC.
    private static RuntimeException translate(Throwable error) {

        if (error instanceof RuntimeException runtime) {
            return runtime;
        }
        if (error instanceof Error fatal) {
            throw fatal;
        }
        return new DataAccessException(
                "Database operation failed: " + error.getMessage(), error);
    }

    private static void rollbackQuietly(Connection connection, Throwable cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackError) {
            cause.addSuppressed(rollbackError);
        }
    }
}
