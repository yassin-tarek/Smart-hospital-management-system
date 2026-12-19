package com.careflow.util;

import com.careflow.model.enums.Permission;

import java.util.List;

/**
 * Every screen in the sidebar.
 *
 * A user sees a screen when they hold AT LEAST ONE of its permissions.
 * A screen with no permissions is open to every logged-in user.
 *
 * To add a new screen: add a constant here and its FXML file.
 * Nothing else in the navigation code changes (open/closed principle).
 */
public enum Screen {

    OVERVIEW("Overview", "/fxml/placeholder.fxml"),
    PATIENTS("Patients", "/fxml/patients.fxml",
            Permission.PATIENT_MANAGE),
    APPOINTMENTS("Appointments", "/fxml/placeholder.fxml",
            Permission.APPOINTMENT_MANAGE),
    QUEUE("Patient Queue", "/fxml/placeholder.fxml",
            Permission.QUEUE_MANAGE, Permission.QUEUE_CALL),
    CONSULTATIONS("Consultations", "/fxml/placeholder.fxml",
            Permission.CONSULTATION_MANAGE),
    PHARMACY("Pharmacy", "/fxml/placeholder.fxml",
            Permission.PHARMACY_MANAGE),
    BILLING("Billing", "/fxml/placeholder.fxml",
            Permission.BILLING_MANAGE),
    REPORTS("Reports", "/fxml/placeholder.fxml",
            Permission.REPORT_VIEW),
    ADMINISTRATION("Administration", "/fxml/administration.fxml",
            Permission.ADMIN_MANAGE);

    private final String title;
    private final String fxmlPath;
    private final List<Permission> anyOf;

    Screen(String title, String fxmlPath, Permission... anyOf) {
        this.title = title;
        this.fxmlPath = fxmlPath;
        this.anyOf = List.of(anyOf);
    }

    public String getTitle() {
        return title;
    }

    public String getFxmlPath() {
        return fxmlPath;
    }

    /** The permissions that open this screen (empty means everyone). */
    public List<Permission> getAnyOf() {
        return anyOf;
    }
}
