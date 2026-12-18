package com.careflow.exception;

/** Wraps a SQLException so that upper layers do not depend on JDBC. */
public class DataAccessException extends HospitalException {

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
