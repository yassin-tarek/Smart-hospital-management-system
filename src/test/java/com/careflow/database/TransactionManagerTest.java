package com.careflow.database;

import com.careflow.Check;
import com.careflow.TestCase;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.DataAccessException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Uses a temporary database file, so the real data is never touched. */
public class TransactionManagerTest implements TestCase {

    @Override
    public String name() {
        return "TransactionManager";
    }

    @Override
    public void run() throws Exception {

        Path file = Files.createTempFile("careflow-tx-", ".db");
        String previous = System.getProperty(DatabaseConnection.URL_PROPERTY);
        System.setProperty(DatabaseConnection.URL_PROPERTY,
                "jdbc:sqlite:" + file.toAbsolutePath());

        try {
            TransactionManager tm = new TransactionManager();
            createTables(tm);

            commitKeepsData(tm);
            businessErrorRollsBackAndPassesThrough(tm);
            halfFinishedWorkSavesNothing(tm);
            sqlErrorBecomesDataAccessException(tm);
            constraintViolationIsDetected(tm);
            nestedWriteIsRejected(tm);
            twentyThreadsOneManager(tm);
            twentyThreadsTwoManagers(tm, new TransactionManager());

        } finally {
            if (previous == null) {
                System.clearProperty(DatabaseConnection.URL_PROPERTY);
            } else {
                System.setProperty(DatabaseConnection.URL_PROPERTY, previous);
            }
            deleteQuietly(file);
            deleteQuietly(Path.of(file + "-wal"));
            deleteQuietly(Path.of(file + "-shm"));
        }
    }

    // ---------- tests ----------

    private void commitKeepsData(TransactionManager tm) {
        tm.write(c -> insertNote(c, 1, "saved"));
        Check.equalTo(1, countNotes(tm), "A finished write must be saved");
    }

    private void businessErrorRollsBackAndPassesThrough(TransactionManager tm) {
        BusinessRuleException thrown = Check.expectThrows(
                BusinessRuleException.class,
                () -> tm.write(c -> {
                    insertNote(c, 2, "will vanish");
                    throw new BusinessRuleException("Slot just taken");
                }),
                "A business error must reach the caller unchanged");

        Check.equalTo("Slot just taken", thrown.getMessage(), "Message kept");
        Check.equalTo(1, countNotes(tm), "The insert must be rolled back");
    }

    private void halfFinishedWorkSavesNothing(TransactionManager tm) {
        // Second insert breaks the PRIMARY KEY, so the first must go too.
        Check.expectThrows(DataAccessException.class,
                () -> tm.write(c -> {
                    insertNote(c, 10, "first");
                    insertNote(c, 10, "duplicate id");
                    return null;
                }),
                "Duplicate id must fail");

        Check.equalTo(1, countNotes(tm), "Nothing from a failed write is kept");
    }

    private void sqlErrorBecomesDataAccessException(TransactionManager tm) {
        Check.expectThrows(DataAccessException.class,
                () -> tm.read(c -> {
                    try (Statement s = c.createStatement()) {
                        s.executeQuery("SELECT * FROM table_that_does_not_exist");
                    }
                    return null;
                }),
                "SQLException must be wrapped");
    }

    private void constraintViolationIsDetected(TransactionManager tm) {
        DataAccessException error = Check.expectThrows(
                DataAccessException.class,
                () -> tm.write(c -> {
                    insertNote(c, 1, "same id as the saved note");
                    return null;
                }),
                "Duplicate key must fail");

        Check.isTrue(TransactionManager.isConstraintViolation(error),
                "A UNIQUE failure must be recognised as a constraint violation");
        Check.isFalse(TransactionManager.isConstraintViolation(
                        new RuntimeException("other")),
                "A normal error is not a constraint violation");
    }

    private void nestedWriteIsRejected(TransactionManager tm) {
        Check.expectThrows(IllegalStateException.class,
                () -> tm.write(c -> tm.write(inner -> null)),
                "write inside write would deadlock, so it is refused");
    }

    private void twentyThreadsOneManager(TransactionManager tm) throws Exception {
        resetCounter(tm);
        runIncrements(tm, tm, 20);
        Check.equalTo(20, readCounter(tm), "No increment may be lost (one manager)");
    }

    private void twentyThreadsTwoManagers(
            TransactionManager a, TransactionManager b) throws Exception {
        // Two managers = two locks = like two copies of the application.
        // Only SQLite's own locking protects the data here.
        resetCounter(a);
        runIncrements(a, b, 20);
        Check.equalTo(20, readCounter(a), "No increment may be lost (two managers)");
    }

    // ---------- helpers ----------

    private void runIncrements(TransactionManager a, TransactionManager b,
                               int threads) throws Exception {

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Object>> results = new ArrayList<>();

        try {
            for (int i = 0; i < threads; i++) {
                TransactionManager tm = (i % 2 == 0) ? a : b;
                results.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    tm.write(c -> {
                        int value = counterValue(c);
                        try (PreparedStatement s = c.prepareStatement(
                                "UPDATE counter SET value = ? WHERE id = 1")) {
                            s.setInt(1, value + 1);
                            s.executeUpdate();
                        }
                        return null;
                    });
                    return null;
                }));
            }

            ready.await();
            go.countDown();

            for (Future<Object> result : results) {
                result.get(30, TimeUnit.SECONDS); // rethrows any failure
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private void createTables(TransactionManager tm) {
        tm.write(c -> {
            try (Statement s = c.createStatement()) {
                s.execute("CREATE TABLE note (id INTEGER PRIMARY KEY, "
                        + "text TEXT NOT NULL)");
                s.execute("CREATE TABLE counter (id INTEGER PRIMARY KEY, "
                        + "value INTEGER NOT NULL)");
                s.execute("INSERT INTO counter VALUES (1, 0)");
            }
            return null;
        });
    }

    private Object insertNote(Connection c, int id, String text)
            throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "INSERT INTO note(id, text) VALUES (?, ?)")) {
            s.setInt(1, id);
            s.setString(2, text);
            s.executeUpdate();
        }
        return null;
    }

    private int countNotes(TransactionManager tm) {
        return tm.read(c -> {
            try (Statement s = c.createStatement();
                 ResultSet r = s.executeQuery("SELECT COUNT(*) FROM note")) {
                r.next();
                return r.getInt(1);
            }
        });
    }

    private void resetCounter(TransactionManager tm) {
        tm.write(c -> {
            try (Statement s = c.createStatement()) {
                s.executeUpdate("UPDATE counter SET value = 0 WHERE id = 1");
            }
            return null;
        });
    }

    private int readCounter(TransactionManager tm) {
        return tm.read(this::counterValue);
    }

    private int counterValue(Connection c) throws SQLException {
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery(
                     "SELECT value FROM counter WHERE id = 1")) {
            r.next();
            return r.getInt(1);
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // A leftover temp file is harmless.
        }
    }
}
