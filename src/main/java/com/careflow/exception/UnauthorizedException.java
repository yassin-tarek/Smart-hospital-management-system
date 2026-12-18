package com.careflow.exception;

/** Thrown when the logged-in user does not have the needed permission. */
public class UnauthorizedException extends HospitalException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
