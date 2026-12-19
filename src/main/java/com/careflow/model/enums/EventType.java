package com.careflow.model.enums;

/** Domain events broadcast through EventBus so live screens refresh automatically. */
public enum EventType {
    PATIENT,
    APPOINTMENT,
    QUEUE,
    STOCK,
    INVOICE
}
