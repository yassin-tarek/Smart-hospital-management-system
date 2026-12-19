package com.careflow.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Opens connections to the SQLite file. Every connection gets the same
 * settings, so every DAO and every thread behaves the same way.
 */
public class DatabaseConnection {

    /**
     * Tests set this system property to point at a temporary database
     * file. When it is not set, the real database is used.
     */
    public static final String URL_PROPERTY = "careflow.db.url";

    private static final String DEFAULT_URL = "jdbc:sqlite:data/hospital.db";

    private DatabaseConnection() {
        // Prevent creating objects from this class.
    }

    public static Connection getConnection() throws SQLException {

        Properties settings = new Properties();
        settings.setProperty("foreign_keys", "true");      // off by default in SQLite
        settings.setProperty("busy_timeout", "5000");      // wait up to 5 s for a lock
        settings.setProperty("journal_mode", "WAL");       // readers work during a write
        settings.setProperty("transaction_mode", "IMMEDIATE"); // take the write lock early

        Connection connection =
                DriverManager.getConnection(url(), settings);

        // Kept as a second safety net in case a driver ignores the property.
        try (var statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
        }

        return connection;
    }

    private static String url() {
        return System.getProperty(URL_PROPERTY, DEFAULT_URL);
    }
}