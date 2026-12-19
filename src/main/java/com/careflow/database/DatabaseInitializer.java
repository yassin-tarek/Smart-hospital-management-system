package com.careflow.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseInitializer {

    private static final String SCHEMA_FILE = "/db/schema.sql";
    private static final String SEED_FILE = "/db/seed.sql";

    private DatabaseInitializer() {
        // Prevent creating objects from this class.
    }

    public static void initialize() {

        try (Connection connection =
                     DatabaseConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                executeScript(connection, SCHEMA_FILE);

                if (!isDatabaseInitialized(connection)) {
                    executeScript(connection, SEED_FILE);
                    markDatabaseInitialized(connection);
                }

                connection.commit();

            } catch (Exception e) {
                connection.rollback();
                throw e;
            }

        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to initialize hospital database.", e
            );
        }
    }

    private static boolean isDatabaseInitialized(
            Connection connection) throws SQLException {

        String sql = """
                SELECT COUNT(*)
                FROM app_setting
                WHERE setting_key = 'database_initialized'
                """;

        try (Statement statement = connection.createStatement();
             var result = statement.executeQuery(sql)) {

            return result.next() && result.getInt(1) > 0;
        }
    }

    private static void markDatabaseInitialized(
            Connection connection) throws SQLException {

        String sql = """
                INSERT INTO app_setting(setting_key, setting_value)
                VALUES ('database_initialized', 'true')
                """;

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private static void executeScript(
            Connection connection, String resourcePath)
            throws IOException, SQLException {

        String script = readResource(resourcePath);

        try (Statement statement = connection.createStatement()) {
            for (String sql : splitSqlStatements(script)) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
        }
    }

    private static String readResource(String resourcePath)
            throws IOException {

        try (InputStream input =
                     DatabaseInitializer.class.getResourceAsStream(resourcePath)) {

            if (input == null) {
                throw new IOException(
                        "SQL resource not found: " + resourcePath
                );
            }

            return new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }
    }

    /*
     * Splits SQL statements while preserving semicolons
     * inside quoted strings and trigger bodies.
     */
    private static java.util.List<String> splitSqlStatements(
            String script) {

        java.util.List<String> statements = new java.util.ArrayList<>();

        StringBuilder current = new StringBuilder();

        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inBacktick = false;
        boolean inBracket = false;
        boolean inTrigger = false;

        String[] lines = script.split("\\R");

        for (String line : lines) {

            String trimmed = line.trim();

            if (trimmed.startsWith("--")) {
                continue;
            }

            if (trimmed.matches("(?i)^CREATE\\s+TRIGGER\\b.*")) {
                inTrigger = true;
            }

            for (int i = 0; i < line.length(); i++) {

                char c = line.charAt(i);
                current.append(c);

                if (c == '\'' && !inDoubleQuote &&
                        !inBacktick && !inBracket) {

                    if (inSingleQuote && i + 1 < line.length()
                            && line.charAt(i + 1) == '\'') {
                        current.append(line.charAt(++i));
                    } else {
                        inSingleQuote = !inSingleQuote;
                    }

                } else if (c == '"' && !inSingleQuote &&
                        !inBacktick && !inBracket) {

                    inDoubleQuote = !inDoubleQuote;

                } else if (c == '`' && !inSingleQuote &&
                        !inDoubleQuote && !inBracket) {

                    inBacktick = !inBacktick;

                } else if (c == '[' && !inSingleQuote &&
                        !inDoubleQuote && !inBacktick) {

                    inBracket = true;

                } else if (c == ']' && inBracket) {

                    inBracket = false;
                }

                if (c == ';' && !inSingleQuote &&
                        !inDoubleQuote && !inBacktick &&
                        !inBracket && !inTrigger) {

                    statements.add(current.toString().trim());
                    current.setLength(0);
                }
            }

            current.append('\n');

            if (inTrigger &&
                    trimmed.equalsIgnoreCase("END;")) {

                statements.add(current.toString().trim());
                current.setLength(0);
                inTrigger = false;
            }
        }

        if (!current.toString().isBlank()) {
            statements.add(current.toString().trim());
        }

        return statements;
    }
}
