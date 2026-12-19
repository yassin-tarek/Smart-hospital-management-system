package com.careflow.controller;

import com.careflow.database.TransactionManager;
import com.careflow.exception.HospitalException;
import com.careflow.model.Patient;
import com.careflow.service.PatientService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.ErrorMessages;
import com.careflow.util.ValidationResult;
import com.careflow.util.Validator;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * The dialog for registering or editing one patient.
 * The caller hands it the patient to edit (or null for a new one) through
 * setPatient before the dialog is shown.
 */
public class PatientFormController {

    @FXML private Label titleLabel;
    @FXML private TextField fullNameField;
    @FXML private TextField phoneField;
    @FXML private DatePicker birthDatePicker;
    @FXML private TextField addressField;
    @FXML private TextField emergencyNameField;
    @FXML private TextField emergencyPhoneField;
    @FXML private TextArea allergiesArea;
    @FXML private Label errorLabel;
    @FXML private Button saveButton;
    @FXML private Button cancelButton;

    private final PatientService patientService;
    private final BackgroundRunner runner;

    private Patient existing;   // null when registering a new patient

    public PatientFormController(
            PatientService patientService, BackgroundRunner runner) {

        this.patientService = patientService;
        this.runner = runner;
    }

    @FXML
    private void initialize() {

        // Typing 1992-03-14 works as well as picking from the calendar.
        birthDatePicker.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date == null ? "" : date.toString();
            }

            @Override
            public LocalDate fromString(String text) {
                try {
                    return text == null || text.isBlank()
                            ? null : LocalDate.parse(text.trim());
                } catch (DateTimeParseException e) {
                    return null;
                }
            }
        });
        birthDatePicker.setPromptText("yyyy-mm-dd");

        hideError();
    }

    /** Called by the Navigator before the dialog is shown. */
    public void setPatient(Patient patient) {

        existing = patient;

        if (patient == null) {
            titleLabel.setText("New patient");
            return;
        }

        titleLabel.setText("Edit " + patient.getCode());
        fullNameField.setText(patient.getFullName());
        phoneField.setText(patient.getPhone());
        birthDatePicker.setValue(patient.getDateOfBirth());
        addressField.setText(patient.getAddress());
        emergencyNameField.setText(patient.getEmergencyName());
        emergencyPhoneField.setText(patient.getEmergencyPhone());
        allergiesArea.setText(patient.getAllergies());
    }

    @FXML
    private void handleSave() {

        hideError();

        String fullName = fullNameField.getText();
        String phone = phoneField.getText();
        String address = addressField.getText();
        LocalDate birthDate = birthDatePicker.getValue();
        String emergencyName = emergencyNameField.getText();
        String emergencyPhone = emergencyPhoneField.getText();
        String allergies = blankToNull(allergiesArea.getText());

        ValidationResult check = Validator.validatePatient(
                fullName, phone, address, birthDate,
                emergencyName, emergencyPhone);

        if (!check.isValid()) {
            showError(check.message());
            return;
        }

        Patient patient;
        try {
            patient = build(fullName, phone, address, birthDate,
                    emergencyName, emergencyPhone, allergies);
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
            return;
        }

        setBusy(true);
        runner.run(() -> save(patient), saved -> close(), this::handleFailure);
    }

    @FXML
    private void handleCancel() {
        close();
    }

    // ---------- helpers ----------

    private Patient build(String fullName, String phone, String address,
                          LocalDate birthDate, String emergencyName,
                          String emergencyPhone, String allergies) {

        if (existing == null) {
            return new Patient(fullName, phone, address, birthDate,
                    emergencyName, emergencyPhone, allergies);
        }

        return new Patient(existing.getId(), fullName, phone, address,
                birthDate, emergencyName, emergencyPhone, allergies,
                existing.isActive(), existing.getCreatedAt());
    }

    private boolean save(Patient patient) throws SQLException {

        if (existing == null) {
            patientService.registerPatient(patient);
            return true;
        }

        if (!patientService.updatePatient(patient)) {
            throw new HospitalException("This patient no longer exists.");
        }
        return true;
    }

    private void handleFailure(Throwable error) {

        setBusy(false);

        if (TransactionManager.isConstraintViolation(error)) {
            showError("A patient with the same name, phone number and "
                    + "date of birth is already registered.");
        } else {
            showError(ErrorMessages.of(error));
        }
    }

    private void setBusy(boolean busy) {
        saveButton.setDisable(busy);
        cancelButton.setDisable(busy);
        saveButton.setText(busy ? "Saving..." : "Save");
    }

    private void close() {
        ((Stage) saveButton.getScene().getWindow()).close();
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void hideError() {
        errorLabel.setText("");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
