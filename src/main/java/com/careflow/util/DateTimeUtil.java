package com.careflow.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Parses SQLite ISO-8601 and CURRENT_TIMESTAMP strings consistently. */
public final class DateTimeUtil {

    private static final DateTimeFormatter SQLITE_SPACE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DISPLAY_DT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private DateTimeUtil() {
    }

    public static LocalDateTime parseDateTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.contains("T")) {
            return LocalDateTime.parse(trimmed);
        }
        if (trimmed.length() == 10) {
            return LocalDate.parse(trimmed).atStartOfDay();
        }
        if (trimmed.length() > 19) {
            trimmed = trimmed.substring(0, 19);
        }
        if (trimmed.length() == 16) {
            trimmed = trimmed + ":00";
        }
        return LocalDateTime.parse(trimmed, SQLITE_SPACE);
    }

    public static String toIso(LocalDateTime dateTime) {
        if (dateTime == null) {
            return null;
        }
        return dateTime.withSecond(0).withNano(0).toString();
    }

    public static String formatDisplay(LocalDateTime dateTime) {
        return dateTime == null ? "-" : dateTime.format(DISPLAY_DT);
    }
}
