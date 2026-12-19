package com.careflow.controller;

import com.careflow.util.Screen;
import javafx.fxml.FXML;
import javafx.scene.control.Label;

/**
 * Shown for screens that are not built yet.
 * Each later phase replaces the placeholder with the real screen by
 * changing one line in the Screen enum.
 */
public class PlaceholderController {

    @FXML private Label titleLabel;
    @FXML private Label messageLabel;

    public void setScreen(Screen screen) {
        titleLabel.setText(screen.getTitle());
        messageLabel.setText("This screen will be built in a later phase.");
    }
}
