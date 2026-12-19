package com.careflow.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class QueueEntry {

    private final int id;
    private final int appointmentId;
    private final LocalDate queueDate;
    private final int tokenNo;
    private final String priority;
    private final String status;
    private final int missedCalls;
    private final LocalDateTime checkedInAt;
    private final LocalDateTime calledAt;

    public QueueEntry(
            int id,
            int appointmentId,
            LocalDate queueDate,
            int tokenNo,
            String priority,
            String status,
            int missedCalls,
            LocalDateTime checkedInAt,
            LocalDateTime calledAt
    ) {
        this.id = id;
        this.appointmentId = appointmentId;
        this.queueDate = queueDate;
        this.tokenNo = tokenNo;
        this.priority = priority;
        this.status = status;
        this.missedCalls = missedCalls;
        this.checkedInAt = checkedInAt;
        this.calledAt = calledAt;
    }

    public int getId() {
        return id;
    }

    public int getAppointmentId() {
        return appointmentId;
    }

    public LocalDate getQueueDate() {
        return queueDate;
    }

    public int getTokenNo() {
        return tokenNo;
    }

    public String getPriority() {
        return priority;
    }

    public String getStatus() {
        return status;
    }

    public int getMissedCalls() {
        return missedCalls;
    }

    public LocalDateTime getCheckedInAt() {
        return checkedInAt;
    }

    public LocalDateTime getCalledAt() {
        return calledAt;
    }
}
