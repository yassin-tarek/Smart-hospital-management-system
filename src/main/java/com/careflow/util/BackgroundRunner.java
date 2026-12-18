package com.careflow.util;

import javafx.concurrent.Task;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Runs slow work (database, password hashing) on a worker thread so the
 * window never freezes. The two callbacks run back on the JavaFX thread,
 * so they may touch the screen safely.
 */
public class BackgroundRunner {

    // Daemon threads do not stop the program from closing.
    private final ExecutorService executor =
            Executors.newCachedThreadPool(runnable -> {
                Thread thread = new Thread(runnable, "careflow-worker");
                thread.setDaemon(true);
                return thread;
            });

    public <T> void run(
            Callable<T> work,
            Consumer<T> onSuccess,
            Consumer<Throwable> onError) {

        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };

        task.setOnSucceeded(event -> onSuccess.accept(task.getValue()));
        task.setOnFailed(event -> onError.accept(task.getException()));

        executor.execute(task);
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
