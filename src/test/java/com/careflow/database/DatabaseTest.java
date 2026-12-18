
package com.careflow.database;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

public class DatabaseTest {

    public static void main(String[] args) {

        try {
            // Initialize database
            DatabaseInitializer.initialize();

            // Connect to database
            try (Connection connection = DatabaseConnection.getConnection();
                 Statement statement = connection.createStatement()) {

                System.out.println("========== DATABASE TEST ==========");

                // Test 1: Count tables
                testQuery(statement,
                        "SELECT COUNT(*) FROM sqlite_master " +
                        "WHERE type = 'table' AND name NOT LIKE 'sqlite_%'",
                        "Total Tables");

                // Test 2: Count patients
                testQuery(statement,
                        "SELECT COUNT(*) FROM patient",
                        "Total Patients");

                // Test 3: Count doctors
                testQuery(statement,
                        "SELECT COUNT(*) FROM doctor",
                        "Total Doctors");

                // Test 4: Count appointments
                testQuery(statement,
                        "SELECT COUNT(*) FROM appointment",
                        "Total Appointments");

                // Test 5: Count medications
                testQuery(statement,
                        "SELECT COUNT(*) FROM medication",
                        "Total Medications");

                // Test 6: Test invoice_balance view
                testQuery(statement,
                        "SELECT COUNT(*) FROM invoice_balance",
                        "Invoice Balance View");

                System.out.println("===================================");
                System.out.println("All database tests completed!");

            }

        } catch (Exception e) {
            System.out.println("DATABASE TEST FAILED!");
            e.printStackTrace();
        }
    }

    private static void testQuery(
            Statement statement,
            String sql,
            String testName) throws Exception {

        try (ResultSet result = statement.executeQuery(sql)) {

            if (result.next()) {
                System.out.println(
                        testName + ": " + result.getInt(1)
                );
            }
        }
    }
}
