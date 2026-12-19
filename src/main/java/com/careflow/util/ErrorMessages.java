package com.careflow.util;

import com.careflow.database.TransactionManager;
import com.careflow.exception.HospitalException;

/**
 * Turns any exception into a sentence that is safe to show a user.
 * Our own exceptions and the model's validation messages are already
 * written for people. Anything unexpected is logged and hidden.
 */
public final class ErrorMessages {

    private static final String GENERIC =
            "Something went wrong. Please try again.";

    private ErrorMessages() {
        // Prevent creating objects from this class.
    }

    public static String of(Throwable error) {

        if (error instanceof HospitalException
                || error instanceof IllegalArgumentException
                || error instanceof IllegalStateException) {

            String message = error.getMessage();
            if (message != null && !message.isBlank()) {
                return message;
            }
        }

        if (TransactionManager.isConstraintViolation(error)) {
            return "This change conflicts with existing data "
                    + "(for example, a duplicate).";
        }

        error.printStackTrace();
        return GENERIC;
    }
}
