package com.careflow.model;

/** Read-only aggregate row for daily appointment counts. */
public record DailyCount(String date, int count) {
}
