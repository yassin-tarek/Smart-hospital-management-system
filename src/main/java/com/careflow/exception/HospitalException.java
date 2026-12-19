package com.careflow.exception;

/**
 * Base class for every error that CareFlow raises on purpose.
 * It is unchecked, so methods do not need "throws" for it.
 * The message is written so that it can be shown directly to the user.
 */
public class HospitalException extends RuntimeException {

    public HospitalException(String message) {
        super(message);
    }

    public HospitalException(String message, Throwable cause) {
        super(message, cause);
    }
}
