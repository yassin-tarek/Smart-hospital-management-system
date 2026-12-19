package com.careflow.util;

import com.careflow.model.enums.Role;

/** Turns enum constants into text for people: NO_SHOW becomes "No show". */
public final class Labels {

    private Labels() {
        // Prevent creating objects from this class.
    }

    public static String of(Enum<?> value) {

        if (value == Role.ADMIN) {
            return "Administrator";
        }

        String text = value.name().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
