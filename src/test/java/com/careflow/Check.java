package com.careflow;

/** Tiny assertion helpers. They replace a testing framework. */
public final class Check {

    /** Code that is allowed to throw. */
    public interface Action {
        void run() throws Exception;
    }

    private Check() {
        // Prevent creating objects from this class.
    }

    public static void isTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void isFalse(boolean condition, String message) {
        isTrue(!condition, message);
    }

    public static void equalTo(Object expected, Object actual, String message) {
        boolean same = expected == null ? actual == null : expected.equals(actual);
        if (!same) {
            throw new AssertionError(
                    message + " (expected " + expected + " but was " + actual + ")");
        }
    }

    /** Passes only when the action throws exactly this kind of exception. */
    public static <T extends Throwable> T expectThrows(
            Class<T> type, Action action, String message) {

        try {
            action.run();
        } catch (Throwable thrown) {
            if (type.isInstance(thrown)) {
                return type.cast(thrown);
            }
            throw new AssertionError(
                    message + " (expected " + type.getSimpleName()
                            + " but got " + thrown.getClass().getSimpleName() + ")");
        }
        throw new AssertionError(
                message + " (expected " + type.getSimpleName()
                        + " but nothing was thrown)");
    }
}
