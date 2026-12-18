
package com.careflow.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseConstraintTest {

    public static void main(String[] args) {

        try (Connection connection = DatabaseConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                System.out.println("===== DATABASE CONSTRAINT TESTS =====");

                testForeignKey(connection);
                testOverpayment(connection);
                testOverdispensing(connection);

                // Remove all temporary test data
                connection.rollback();

                System.out.println("=====================================");
                System.out.println("All tests completed.");

            } catch (Exception e) {
                connection.rollback();
                throw e;
            }

        } catch (Exception e) {
            System.out.println("TEST FAILED!");
            e.printStackTrace();
        }
    }

    // Test 1: Foreign Key
    private static void testForeignKey(Connection connection)
            throws SQLException {

        String sql = """
                INSERT INTO activity_log (user_id, action)
                VALUES (999999, 'TEST')
                """;

        try (Statement statement = connection.createStatement()) {

            statement.executeUpdate(sql);

            System.out.println("Foreign Key Test: FAILED");
        } catch (SQLException e) {

            System.out.println("Foreign Key Test: PASSED");
            System.out.println("Invalid user ID was rejected.");
        }
    }

    // Test 2: Overpayment Trigger
    private static void testOverpayment(Connection connection)
            throws SQLException {

        int patientId = getFirstId(connection, "patient");
        int userId = getFirstId(connection, "app_user");

        // Create a temporary invoice
        String invoiceSql = """
                INSERT INTO invoice (patient_id, created_by)
                VALUES (?, ?)
                """;

        int invoiceId;

        try (PreparedStatement statement =
                     connection.prepareStatement(invoiceSql)) {

            statement.setInt(1, patientId);
            statement.setInt(2, userId);
            statement.executeUpdate();

            invoiceId = getLastInsertedId(connection);
        }

        // Add an invoice item worth 100 EGP (10000 piastres)
        String itemSql = """
                INSERT INTO invoice_item
                (invoice_id, item_type, description, quantity, unit_price)
                VALUES (?, 'SERVICE', 'Test Service', 1, 10000)
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(itemSql)) {

            statement.setInt(1, invoiceId);
            statement.executeUpdate();
        }

        // Attempt to pay 101 EGP
        String paymentSql = """
                INSERT INTO payment
                (invoice_id, amount, method, request_token, received_by)
                VALUES (?, 10100, 'CASH', 'TEST_OVERPAY_001', ?)
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(paymentSql)) {

            statement.setInt(1, invoiceId);
            statement.setInt(2, userId);
            statement.executeUpdate();

            System.out.println("Overpayment Test: FAILED");

        } catch (SQLException e) {

            System.out.println("Overpayment Test: PASSED");
            System.out.println("Payment exceeding invoice balance was rejected.");
        }
    }

    // Test 3: Overdispensing Trigger
    private static void testOverdispensing(Connection connection)
            throws SQLException {

        int prescriptionItemId = getFirstId(
                connection, "prescription_item");

        int pharmacistId = getUserIdByRole(connection, "PHARMACIST");

        int prescribedQuantity;
        int alreadyDispensed;

        String quantitySql = """
                SELECT
                    pi.quantity,
                    COALESCE(SUM(dr.quantity), 0)
                FROM prescription_item pi
                LEFT JOIN dispense_record dr
                    ON dr.prescription_item_id = pi.id
                WHERE pi.id = ?
                GROUP BY pi.id
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(quantitySql)) {

            statement.setInt(1, prescriptionItemId);

            try (ResultSet result = statement.executeQuery()) {

                if (!result.next()) {
                    throw new SQLException("Prescription item not found.");
                }

                prescribedQuantity = result.getInt(1);
                alreadyDispensed = result.getInt(2);
            }
        }

        int excessiveQuantity =
                prescribedQuantity - alreadyDispensed + 1;

        String dispenseSql = """
                INSERT INTO dispense_record
                (prescription_item_id, pharmacist_id, quantity)
                VALUES (?, ?, ?)
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(dispenseSql)) {

            statement.setInt(1, prescriptionItemId);
            statement.setInt(2, pharmacistId);
            statement.setInt(3, excessiveQuantity);

            statement.executeUpdate();

            System.out.println("Overdispensing Test: FAILED");

        } catch (SQLException e) {

            System.out.println("Overdispensing Test: PASSED");
            System.out.println("Excessive medication quantity was rejected.");
        }
    }

    // Get the first available ID from a table
    private static int getFirstId(
            Connection connection, String table)
            throws SQLException {

        String sql = "SELECT id FROM " + table + " LIMIT 1";

        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {

            if (result.next()) {
                return result.getInt("id");
            }

            throw new SQLException("No records found in " + table);
        }
    }

    // Get user ID by role
    private static int getUserIdByRole(
            Connection connection, String role)
            throws SQLException {

        String sql = "SELECT id FROM app_user WHERE role = ? LIMIT 1";

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, role);

            try (ResultSet result = statement.executeQuery()) {

                if (result.next()) {
                    return result.getInt("id");
                }

                throw new SQLException(
                        "No user found with role: " + role);
            }
        }
    }

    // Get the last inserted ID
    private static int getLastInsertedId(Connection connection)
            throws SQLException {

        String sql = "SELECT last_insert_rowid()";

        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {

            result.next();
            return result.getInt(1);
        }
    }
}
