package com.careflow.model;

/** Read-only aggregate row for daily collected revenue (in piasters). */
public record DailyRevenue(String date, long amount) {
}
