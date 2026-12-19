package com.careflow.util;

import java.time.LocalDate;
import java.util.regex.Pattern;

/** Checks form input before it is sent to a service. */
public final class Validator {

    private static final Pattern PHONE = Pattern.compile("\\+?[0-9]{7,15}");
    private static final int MAX_NAME_LENGTH = 100;
    private static final LocalDate EARLIEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);

    private Validator() {
        // Prevent creating objects from this class.
    }

    /** Spaces and dashes are ignored: "0101 234-5678" is accepted. */
    public static boolean isPhone(String text) {
        if (text == null) {
            return false;
        }
        return PHONE.matcher(text.replaceAll("[\\s-]", "")).matches();
    }

    public static ValidationResult validatePatient(
            String fullName,
            String phone,
            String address,
            LocalDate dateOfBirth,
            String emergencyName,
            String emergencyPhone) {

        ValidationResult result = new ValidationResult();

        if (isBlank(fullName)) {
            result.add("Full name is required.");
        } else if (fullName.trim().length() > MAX_NAME_LENGTH) {
            result.add("Full name is too long (" + MAX_NAME_LENGTH
                    + " characters at most).");
        }

        if (!isPhone(phone)) {
            result.add("Enter a valid phone number (7 to 15 digits).");
        }

        if (isBlank(address)) {
            result.add("Address is required.");
        }

        if (dateOfBirth == null) {
            result.add("Date of birth is required.");
        } else if (dateOfBirth.isAfter(LocalDate.now())) {
            result.add("Date of birth cannot be in the future.");
        } else if (dateOfBirth.isBefore(EARLIEST_BIRTH_DATE)) {
            result.add("Date of birth is not realistic.");
        }

        if (isBlank(emergencyName)) {
            result.add("Emergency contact name is required.");
        }

        if (!isPhone(emergencyPhone)) {
            result.add("Enter a valid emergency contact phone number.");
        }

        return result;
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
