
package com.careflow.controller;

import com.careflow.dao.DoctorDao;
import com.careflow.dao.QueueDao.QueueDisplayRow;
import com.careflow.model.Doctor;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.QueueStatus;
import com.careflow.model.enums.Role;
import com.careflow.service.AccessControl;
import com.careflow.service.QueueService;
import com.careflow.service.Session;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.sql.SQLException;
import java.util.List;

public class QueueController {

    private final QueueService queueService;
    private final Session session;
    private final AccessControl accessControl;
    private final DoctorDao doctorDao;

    private Integer currentDoctorId;

    @FXML private TableView<QueueDisplayRow> queueTable;
    @FXML private Label messageLabel;

    @FXML private Button refreshButton;
    @FXML private Button callNextButton;
    @FXML private Button startConsultationButton;
    @FXML private Button skipButton;
    @FXML private Button completeButton;

    public QueueController(
            QueueService queueService,
            Session session,
            AccessControl accessControl) {

        this.queueService = queueService;
        this.session = session;
        this.accessControl = accessControl;
        this.doctorDao = new DoctorDao();
    }

    @FXML
    public void initialize() {

        configureTable();
        configurePermissions();

        if (session.getCurrentUser().getRole() == Role.DOCTOR) {
            try {
                Doctor doctor = doctorDao.getDoctorByUserId(
                        session.getCurrentUser().getId());

                if (doctor == null) {
                    showMessage(
                            "No doctor profile is linked to this account.");
                    return;
                }

                currentDoctorId = doctor.getId();

            } catch (SQLException exception) {
                showMessage("Could not load doctor profile: "
                        + exception.getMessage());
                return;
            }
        }

        refreshQueue();

        queueTable.getSelectionModel()
                .selectedItemProperty()
                .addListener((observable, oldValue, newValue) ->
                        updateActionButtons(newValue));
    }

    private void configureTable() {

        TableColumn<QueueDisplayRow, String> tokenColumn =
                new TableColumn<>("Token");

        tokenColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        String.valueOf(data.getValue().tokenNo())));

        TableColumn<QueueDisplayRow, String> patientColumn =
                new TableColumn<>("Patient");

        patientColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        data.getValue().patientName()));

        TableColumn<QueueDisplayRow, String> doctorColumn =
                new TableColumn<>("Doctor");

        doctorColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        data.getValue().doctorName()));

        TableColumn<QueueDisplayRow, String> priorityColumn =
                new TableColumn<>("Priority");

        priorityColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        data.getValue().priority()));

        TableColumn<QueueDisplayRow, String> statusColumn =
                new TableColumn<>("Status");

        statusColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        data.getValue().status()));

        TableColumn<QueueDisplayRow, String> missedColumn =
                new TableColumn<>("Missed Calls");

        missedColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        String.valueOf(data.getValue().missedCalls())));

        TableColumn<QueueDisplayRow, String> checkInColumn =
                new TableColumn<>("Checked In");

        checkInColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        data.getValue().checkedInAt()));

        queueTable.getColumns().clear();
        queueTable.getColumns().add(tokenColumn);
        queueTable.getColumns().add(patientColumn);
        queueTable.getColumns().add(doctorColumn);
        queueTable.getColumns().add(priorityColumn);
        queueTable.getColumns().add(statusColumn);
        queueTable.getColumns().add(missedColumn);
        queueTable.getColumns().add(checkInColumn);

        queueTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
    }

    private void configurePermissions() {

        boolean canCall = accessControl.can(Permission.QUEUE_CALL);
        boolean canManageQueue =
                accessControl.can(Permission.QUEUE_MANAGE);
        boolean canConsult =
                accessControl.can(Permission.CONSULTATION_MANAGE);

        boolean isDoctor =
                session.getCurrentUser().getRole() == Role.DOCTOR;

        callNextButton.setVisible(canCall && isDoctor);
        callNextButton.setManaged(canCall && isDoctor);

        skipButton.setVisible(canManageQueue);
        skipButton.setManaged(canManageQueue);

        startConsultationButton.setVisible(canConsult);
        startConsultationButton.setManaged(canConsult);

        completeButton.setVisible(canConsult);
        completeButton.setManaged(canConsult);
    }

    @FXML
    private void refreshQueue() {

        try {
            List<QueueDisplayRow> entries =
                    queueService.getDailyQueueDetails();

            if (currentDoctorId != null) {
                Doctor doctor =
                        doctorDao.getDoctorById(currentDoctorId);

                if (doctor != null) {
                    String doctorName = doctor.getDisplayName()
                            .replaceFirst("^Dr\\.\\s*", "");

                    entries = entries.stream()
                            .filter(entry ->
                                    entry.doctorName()
                                            .equalsIgnoreCase(doctorName))
                            .toList();
                }
            }

            queueTable.getItems().setAll(entries);

            showMessage("Queue refreshed. " + entries.size()
                    + " patient(s) found.");

        } catch (Exception exception) {
            showMessage("Could not load the queue: "
                    + exception.getMessage());
        }
    }

    @FXML
    private void callNextPatient() {

        if (currentDoctorId == null) {
            showMessage("Only a doctor can call the next patient.");
            return;
        }

        performAction(
                () -> queueService.callNextPatient(currentDoctorId),
                "Next patient called successfully."
        );
    }

    @FXML
    private void startConsultation() {

        QueueDisplayRow selected = getSelectedEntry();
        if (selected == null) return;

        performAction(
                () -> queueService.startConsultation(
                        selected.queueEntryId()),
                "Consultation started successfully."
        );
    }

    @FXML
    private void skipPatient() {

        QueueDisplayRow selected = getSelectedEntry();
        if (selected == null) return;

        performAction(
                () -> queueService.skipPatient(
                        selected.queueEntryId()),
                "Patient skipped successfully."
        );
    }

    @FXML
    private void completePatient() {

        QueueDisplayRow selected = getSelectedEntry();
        if (selected == null) return;

        performAction(
                () -> queueService.completePatient(
                        selected.queueEntryId()),
                "Consultation completed successfully."
        );
    }

    private QueueDisplayRow getSelectedEntry() {

        QueueDisplayRow selected =
                queueTable.getSelectionModel().getSelectedItem();

        if (selected == null) {
            showMessage("Please select a patient first.");
        }

        return selected;
    }

    private void updateActionButtons(QueueDisplayRow selected) {

        if (selected == null) {
            startConsultationButton.setDisable(true);
            skipButton.setDisable(true);
            completeButton.setDisable(true);
            return;
        }

        String status = selected.status();

        startConsultationButton.setDisable(
                !QueueStatus.CALLED.name().equals(status));

        skipButton.setDisable(
                !QueueStatus.WAITING.name().equals(status)
                        && !QueueStatus.CALLED.name().equals(status));

        completeButton.setDisable(
                !QueueStatus.IN_CONSULTATION.name().equals(status));
    }

    private void performAction(
            Runnable action,
            String successMessage) {

        try {
            action.run();
            showMessage(successMessage);
            refreshQueue();

        } catch (Exception exception) {
            showMessage(exception.getMessage() == null
                    ? "The operation failed."
                    : exception.getMessage());
        }
    }

    private void showMessage(String message) {
        messageLabel.setText(message);
    }
}
