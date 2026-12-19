package com.careflow.controller;

import com.careflow.model.Appointment;
import com.careflow.model.Doctor;
import com.careflow.model.Patient;
import com.careflow.service.AppointmentService;
import com.careflow.service.DoctorService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.ErrorMessages;
import com.careflow.util.Labels;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Read-only dialog listing every appointment of one patient, newest first. */
public class PatientHistoryController {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private record History(
            List<Appointment> appointments, Map<Integer, String> doctorNames) { }

    @FXML private Label titleLabel;
    @FXML private Label detailLabel;
    @FXML private Label errorLabel;
    @FXML private TableView<Appointment> historyTable;
    @FXML private TableColumn<Appointment, String> whenColumn;
    @FXML private TableColumn<Appointment, String> doctorColumn;
    @FXML private TableColumn<Appointment, String> statusColumn;
    @FXML private TableColumn<Appointment, String> typeColumn;
    @FXML private TableColumn<Appointment, String> reasonColumn;
    @FXML private Button closeButton;

    private final AppointmentService appointmentService;
    private final DoctorService doctorService;
    private final BackgroundRunner runner;

    // Filled in once the data arrives, so the cell factories can read it.
    private Map<Integer, String> doctorNames = Map.of();

    public PatientHistoryController(
            AppointmentService appointmentService,
            DoctorService doctorService,
            BackgroundRunner runner) {

        this.appointmentService = appointmentService;
        this.doctorService = doctorService;
        this.runner = runner;
    }

    @FXML
    private void initialize() {

        whenColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getStartAt().format(WHEN)));
        doctorColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                doctorNames.getOrDefault(cell.getValue().getDoctorId(), "Unknown")));
        statusColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                Labels.of(cell.getValue().getStatus())));
        typeColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().isWalkIn() ? "Walk-in" : "Booked"));
        reasonColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getReason() == null ? "-" : cell.getValue().getReason()));

        historyTable.setPlaceholder(new Label("No appointments yet."));

        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    /** Called by the Navigator before the dialog is shown. */
    public void setPatient(Patient patient) {

        titleLabel.setText(patient.getFullName() + "  (" + patient.getCode() + ")");

        String allergies = patient.getAllergies() == null
                || patient.getAllergies().isBlank()
                ? "none recorded" : patient.getAllergies();
        detailLabel.setText("Age " + patient.getAge() + "  |  Phone "
                + patient.getPhone() + "  |  Allergies: " + allergies);

        runner.run(
                () -> {
                    Map<Integer, String> names = new HashMap<>();
                    for (Doctor doctor : doctorService.getAllDoctors()) {
                        names.put(doctor.getId(), doctor.getDisplayName());
                    }
                    return new History(
                            appointmentService.findByPatient(patient.getId()), names);
                },
                history -> {
                    doctorNames = history.doctorNames();
                    historyTable.setItems(
                            FXCollections.observableArrayList(history.appointments()));
                },
                error -> {
                    errorLabel.setText(ErrorMessages.of(error));
                    errorLabel.setVisible(true);
                    errorLabel.setManaged(true);
                });
    }

    @FXML
    private void handleClose() {
        ((Stage) closeButton.getScene().getWindow()).close();
    }
}
