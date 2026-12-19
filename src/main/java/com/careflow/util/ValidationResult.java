package com.careflow.util;

import java.util.ArrayList;
import java.util.List;

/** Collects every problem found in a form, so the user sees them all at once. */
public class ValidationResult {

    private final List<String> errors = new ArrayList<>();

    public void add(String error) {
        errors.add(error);
    }

    public boolean isValid() {
        return errors.isEmpty();
    }

    public List<String> getErrors() {
        return List.copyOf(errors);
    }

    /** All problems, one per line, ready to show in a label. */
    public String message() {
        return String.join("\n", errors);
    }
}
