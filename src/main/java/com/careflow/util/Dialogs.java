package com.careflow.util;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

/** Small helpers so every message box looks and behaves the same. */
public final class Dialogs {

    private Dialogs() {
        // Prevent creating objects from this class.
    }

    public static void info(String title, String message) {
        show(Alert.AlertType.INFORMATION, title, message);
    }

    public static void error(String title, String message) {
        show(Alert.AlertType.ERROR, title, message);
    }

    /** Asks OK / Cancel. Returns true when the user chose OK. */
    public static boolean confirm(String title, String message) {
        Alert alert = new Alert(
                Alert.AlertType.CONFIRMATION,
                message,
                ButtonType.OK,
                ButtonType.CANCEL);
        alert.setTitle(title);
        alert.setHeaderText(null);
        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private static void show(
            Alert.AlertType type, String title, String message) {

        Alert alert = new Alert(type, message, ButtonType.OK);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
