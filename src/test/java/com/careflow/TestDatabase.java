package com.careflow;

import com.careflow.database.DatabaseConnection;
import com.careflow.database.TransactionManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Creates a fresh temporary SQLite database initialized with schema.sql and seed.sql
 * using DatabaseConnection.URL_PROPERTY so every test runs cleanly in isolation
 * without touching data/hospital.db.
 */
public final class TestDatabase implements AutoCloseable {

    private final Path file;
    private final String previousUrl;
    private final TransactionManager tx;

    private TestDatabase(Path file, String previousUrl) {
        this.file = file;
        this.previousUrl = previousUrl;
        this.tx = new TransactionManager();
    }

    public static TestDatabase create() throws IOException, SQLException {
        Path tempFile = Files.createTempFile("careflow-test-", ".db");
        String previous = System.getProperty(DatabaseConnection.URL_PROPERTY);
        System.setProperty(DatabaseConnection.URL_PROPERTY,
                "jdbc:sqlite:" + tempFile.toAbsolutePath());

        try (Connection conn = DatabaseConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                executeScript(conn, "/db/schema.sql");
                executeScript(conn, "/db/seed.sql");
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        } catch (Exception e) {
            if (previous == null) {
                System.clearProperty(DatabaseConnection.URL_PROPERTY);
            } else {
                System.setProperty(DatabaseConnection.URL_PROPERTY, previous);
            }
            throw e;
        }
        return new TestDatabase(tempFile, previous);
    }

    public TransactionManager tx() {
        return tx;
    }

    @Override
    public void close() {
        if (previousUrl == null) {
            System.clearProperty(DatabaseConnection.URL_PROPERTY);
        } else {
            System.setProperty(DatabaseConnection.URL_PROPERTY, previousUrl);
        }
        try {
            Files.deleteIfExists(file);
            Files.deleteIfExists(Path.of(file.toString() + "-wal"));
            Files.deleteIfExists(Path.of(file.toString() + "-shm"));
        } catch (IOException ignored) {
            // Best-effort cleanup of temp SQLite files on Windows.
        }
    }

    private static void executeScript(Connection conn, String resourcePath)
            throws IOException, SQLException {
        String script;
        try (InputStream in = TestDatabase.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("SQL resource not found: " + resourcePath);
            }
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        try (Statement st = conn.createStatement()) {
            for (String sql : splitSqlStatements(script)) {
                if (!sql.isBlank()) {
                    st.execute(sql);
                }
            }
        }
    }

    private static List<String> splitSqlStatements(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean inTrigger = false;

        for (String line : script.split("\\R")) {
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
                if (c == '\'' && !inDouble) {
                    if (inSingle && i + 1 < line.length() && line.charAt(i + 1) == '\'') {
                        current.append(line.charAt(++i));
                    } else {
                        inSingle = !inSingle;
                    }
                } else if (c == '"' && !inSingle) {
                    inDouble = !inDouble;
                }
                if (c == ';' && !inSingle && !inDouble && !inTrigger) {
                    statements.add(current.toString().trim());
                    current.setLength(0);
                }
            }
            current.append('\n');
            if (inTrigger && trimmed.equalsIgnoreCase("END;")) {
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
