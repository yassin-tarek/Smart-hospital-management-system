package com.careflow.util;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * Money is stored as whole piasters (1 EGP = 100), so no rounding errors.
 * This class converts between what people type or read (EGP) and that number.
 */
public final class Money {

    private Money() {
        // Prevent creating objects from this class.
    }

    /** "500", "500.5", "1,200.00" and "EGP 75" are all accepted. */
    public static long parse(String text) {

        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Amount is required.");
        }

        String cleaned = text.trim()
                .replaceFirst("(?i)^egp\\s*", "")
                .replace(",", "");

        BigDecimal amount;
        try {
            amount = new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "Enter the amount as a number, for example 500 or 500.50.");
        }

        if (amount.signum() < 0) {
            throw new IllegalArgumentException("Amount cannot be negative.");
        }

        amount = amount.stripTrailingZeros();
        if (amount.scale() > 2) {
            throw new IllegalArgumentException(
                    "Use at most two decimal places.");
        }

        try {
            return amount.movePointRight(2).longValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Amount is too large.");
        }
    }

    /** 50000 becomes "EGP 500.00". */
    public static String format(long piasters) {
        return String.format(Locale.US, "EGP %,.2f", BigDecimal.valueOf(piasters, 2));
    }

    /** 50000 becomes "500.00", for filling an input field. */
    public static String plain(long piasters) {
        return BigDecimal.valueOf(piasters, 2).toPlainString();
    }
}
