package com.careflow.controller;

import com.careflow.model.Patient;
import com.careflow.service.PatientService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.Dialogs;
import com.careflow.util.ErrorMessages;
import com.careflow.util.Navigator;
import com.careflow.util.TableStyles;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.List;

/**
 * The patient directory: search, add, edit, deactivate and open a history.
 * It reads the screen, calls PatientService on a worker thread and shows the
 * result. It contains no business rules and no SQL.
 */
public class PatientController {

    @FXML private TextField searchField;
    @FXML private CheckBox showInactiveCheck;
    @FXML private TableView<Patient> patientTable;
    @FXML private TableColumn<Patient, String> codeColumn;
    @FXML private TableColumn<Patient, String> nameColumn;
    @FXML private TableColumn<Patient, String> phoneColumn;
    @FXML private TableColumn<Patient, Number> ageColumn;
    @FXML private TableColumn<Patient, String> birthColumn;
    @FXML private TableColumn<Patient, String> allergiesColumn;
    @FXML private TableColumn<Patient, String> statusColumn;
    @FXML private Label countLabel;
    @FXML private Label errorLabel;
    @FXML private Button historyButton;
    @FXML private Button editButton;
    @FXML private Button deactivateButton;

    private final PatientService patientService;
    private final Navigator navigator;
    private final BackgroundRunner runner;

    // The last result from the service; the "show inactive" box filters it.
    private List<Patient> loaded = List.of();

    public PatientController(
            PatientService patientService,
            Navigator navigator,
            BackgroundRunner runner) {

        this.patientService = patientService;
        this.navigator = navigator;
        this.runner = runner;
    }

    @FXML
    private void initialize() {

        codeColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(cell.getValue().getCode()));
        nameColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(cell.getValue().getFullName()));
        phoneColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(cell.getValue().getPhone()));
        ageColumn.setCellValueFactory(
                cell -> new SimpleIntegerProperty(cell.getValue().getAge()));
        birthColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(
                        cell.getValue().getDateOfBirth().toString()));
        allergiesColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(orDash(cell.getValue().getAllergies())));
        statusColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(
                        cell.getValue().isActive() ? "Active" : "Inactive"));

        patientTable.setPlaceholder(new Label("No patients to show."));
        TableStyles.dimRows(patientTable, patient -> !patient.isActive());

        patientTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> updateButtons(selected));

        patientTable.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                handleEdit();
            }
        });

        showInactiveCheck.selectedProperty().addListener(
                (observable, previous, selected) -> applyFilter());

        updateButtons(null);
        hideError();
        load("");
    }

    // ---------- buttons ----------

    @FXML
    private void handleSearch() {
        load(searchField.getText());
    }

    @FXML
    private void handleShowAll() {
        searchField.clear();
        load("");
    }

    @FXML
    private void handleNew() {
        navigator.openDialog("/fxml/patientform.fxml", "New patient",
                (PatientFormController form) -> form.setPatient(null));
        load(searchField.getText());
    }

    @FXML
    private void handleEdit() {

        Patient selected = patientTable.getSelectionModel().getSelectedItem();
        if (selected == null || !selected.isActive()) {
            return;
        }

        navigator.openDialog("/fxml/patientform.fxml", "Edit patient",
                (PatientFormController form) -> form.setPatient(selected));
        load(searchField.getText());
    }

    @FXML
    private void handleHistory() {

        Patient selected = patientTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }

        navigator.openDialog("/fxml/patienthistory.fxml", "Visit history",
                (PatientHistoryController history) -> history.setPatient(selected));
    }

    @FXML
    private void handleDeactivate() {

        Patient selected = patientTable.getSelectionModel().getSelectedItem();
        if (selected == null || !selected.isActive()) {
            return;
        }

        boolean confirmed = Dialogs.confirm("Deactivate patient",
                "Deactivate " + selected.getFullName() + "?\n"
                        + "Their history is kept, but they can no longer be "
                        + "edited or booked.");
        if (!confirmed) {
            return;
        }

        hideError();
        runner.run(
                () -> patientService.deactivatePatient(selected.getId()),
                done -> load(searchField.getText()),
                this::fail);
    }

    // ---------- loading and showing ----------

    private void load(String keyword) {

        String text = keyword == null ? "" : keyword.trim();

        runner.run(
                () -> text.isEmpty()
                        ? patientService.getAllPatients()
                        : patientService.searchPatients(text),
                patients -> {
                    loaded = patients;
                    hideError();
                    applyFilter();
                },
                this::fail);
    }

    private void applyFilter() {

        boolean showInactive = showInactiveCheck.isSelected();

        List<Patient> visible = loaded.stream()
                .filter(patient -> showInactive || patient.isActive())
                .toList();

        patientTable.setItems(FXCollections.observableArrayList(visible));
        countLabel.setText(visible.size() == 1
                ? "1 patient" : visible.size() + " patients");
        updateButtons(patientTable.getSelectionModel().getSelectedItem());
    }

    private void updateButtons(Patient selected) {
        boolean none = selected == null;
        historyButton.setDisable(none);
        editButton.setDisable(none || !selected.isActive());
        deactivateButton.setDisable(none || !selected.isActive());
    }

    private void fail(Throwable error) {
        errorLabel.setText(ErrorMessages.of(error));
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void hideError() {
        errorLabel.setText("");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    private static String orDash(String text) {
        return text == null || text.isBlank() ? "-" : text;
    }
}
