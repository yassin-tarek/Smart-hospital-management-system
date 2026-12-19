package com.careflow.controller;

import com.careflow.exception.HospitalException;
import com.careflow.service.AuthService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.Navigator;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

/**
 * Connects the login screen to AuthService.
 * It reads the fields, calls the service and shows the result.
 * It contains no rules and no SQL.
 */
public class LoginController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Button loginButton;
    @FXML private Label errorLabel;

    private final AuthService authService;
    private final Navigator navigator;
    private final BackgroundRunner runner;

    public LoginController(
            AuthService authService,
            Navigator navigator,
            BackgroundRunner runner) {

        this.authService = authService;
        this.navigator = navigator;
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        hideError();
        // Put the cursor in the username box once the window is visible.
        Platform.runLater(usernameField::requestFocus);
    }

    @FXML
    private void handleLogin() {

        String username = usernameField.getText();
        String password = passwordField.getText();

        hideError();
        setBusy(true);

        // Password hashing is slow on purpose, so it runs off the UI thread.
        runner.run(
                () -> authService.login(username, password),
                user -> openMainWindow(),
                this::handleFailure);
    }

    private void openMainWindow() {
        try {
            navigator.showMain();
        } catch (HospitalException e) {
            handleFailure(e);
        }
    }

    private void handleFailure(Throwable error) {
        setBusy(false);
        passwordField.clear();

        if (error instanceof HospitalException) {
            showError(error.getMessage());
        } else {
            error.printStackTrace();
            showError("Something went wrong. Please try again.");
        }

        passwordField.requestFocus();
    }

    private void setBusy(boolean busy) {
        loginButton.setDisable(busy);
        usernameField.setDisable(busy);
        passwordField.setDisable(busy);
        loginButton.setText(busy ? "Signing in..." : "Sign in");
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
    }

    private void hideError() {
        errorLabel.setText("");
        errorLabel.setVisible(false);
    }
}
