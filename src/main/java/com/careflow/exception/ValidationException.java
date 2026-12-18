package com.careflow.exception;

/** Thrown when the data sent to a service is missing or invalid. */
public class ValidationException extends HospitalException {

    public ValidationException(String message) {
        super(message);
    }
}
