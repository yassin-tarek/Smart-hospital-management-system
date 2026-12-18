package com.careflow.exception;

/** Thrown when a request is well formed but breaks a hospital rule. */
public class BusinessRuleException extends HospitalException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
