package com.careflow.controller;

import com.careflow.exception.HospitalException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Consultation;
import com.careflow.model.ConsultationAppointmentView;
import com.careflow.model.MedicalTest;
import com.careflow.model.Medication;
import com.careflow.model.Prescription;
import com.careflow.model.PrescriptionItem;
import com.careflow.model.VitalSigns;
import com.careflow.model.enums.Role;
import com.careflow.model.enums.TestStatus;
import com.careflow.service.ConsultationFacade;
import com.careflow.service.ConsultationService;
import com.careflow.service.Session;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.DateTimeUtil;
import com.careflow.util.Dialogs;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Doctor consultation workspace: select appointment, view medical history,
 * record vitals/diagnosis/tests, build prescription, and complete visit atomically
 * via ConsultationFacade.
 */
public class ConsultationController {

    @FXML private ListView<ConsultationAppointmentView> appointmentList;
    @FXML private Label patientHeaderLabel;
    @FXML private Label allergiesLabel;
    @FXML private Label statusLabel;

    @FXML private TextField systolicField;
    @FXML private TextField diastolicField;
    @FXML private TextField heartRateField;
    @FXML private TextField temperatureField;
    @FXML private TextField oxygenField;

    @FXML private TextArea symptomsArea;
    @FXML private TextArea diagnosisArea;
    @FXML private TextArea notesArea;

    @FXML private TextField testNameField;
    @FXML private TableView<MedicalTest> testsTable;
    @FXML private TableColumn<MedicalTest, String> testNameCol;
    @FXML private TableColumn<MedicalTest, String> testStatusCol;
    @FXML private TableColumn<MedicalTest, String> testResultCol;

    @FXML private ComboBox<Medication> medicationCombo;
    @FXML private TextField dosageField;
    @FXML private TextField frequencyField;
    @FXML private TextField durationField;
    @FXML private TextField quantityField;
    @FXML private TextField instructionsField;

    @FXML private TableView<PrescriptionItem> rxItemsTable;
    @FXML private TableColumn<PrescriptionItem, String> rxMedCol;
    @FXML private TableColumn<PrescriptionItem, String> rxDosageCol;
    @FXML private TableColumn<PrescriptionItem, String> rxFreqCol;
    @FXML private TableColumn<PrescriptionItem, String> rxQtyCol;

    @FXML private ListView<String> historyList;
    @FXML private Button startButton;
    @FXML private Button saveDraftButton;
    @FXML private Button completeButton;

    private final ConsultationService consultationService;
    private final ConsultationFacade consultationFacade;
    private final Session session;
    private final BackgroundRunner runner;

    private final ObservableList<MedicalTest> currentTests = FXCollections.observableArrayList();
    private final ObservableList<PrescriptionItem> currentRxItems = FXCollections.observableArrayList();
    private final Map<Integer, String> medicationNames = new HashMap<>();

    private ConsultationAppointmentView selectedAppointment;
    private Consultation currentConsultation;

    private record WorkspaceLoad(List<ConsultationAppointmentView> appointments,
                                 List<Medication> medications) { }

    private record AppointmentDetail(Optional<Consultation> consultation,
                                     Optional<Prescription> prescription,
                                     List<Consultation> history) { }

    public ConsultationController(ConsultationService consultationService,
                                  ConsultationFacade consultationFacade,
                                  Session session,
                                  BackgroundRunner runner) {
        this.consultationService = consultationService;
        this.consultationFacade = consultationFacade;
        this.session = session;
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        testNameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getTestName()));
        testStatusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus().name()));
        testResultCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getResult() == null ? "Pending" : c.getValue().getResult()));
        testsTable.setItems(currentTests);

        rxMedCol.setCellValueFactory(c -> new SimpleStringProperty(
                medicationNames.getOrDefault(c.getValue().getMedicationId(),
                        "Med #" + c.getValue().getMedicationId())));
        rxDosageCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDosage()));
        rxFreqCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getFrequency()));
        rxQtyCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getQuantity() + " (" + c.getValue().getDurationDays() + "d)"));
        rxItemsTable.setItems(currentRxItems);

        appointmentList.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldVal, newVal) -> onAppointmentSelected(newVal));

        setEditorEnabled(false);
        refresh();
    }

    @FXML
    public void refresh() {
        Integer doctorUserId = session.getCurrentUser().getRole() == Role.DOCTOR
                ? session.getCurrentUser().getId() : null;
        runner.run(
                () -> new WorkspaceLoad(
                        consultationService.activeAppointments(doctorUserId),
                        consultationService.availableMedications()),
                load -> {
                    appointmentList.setItems(FXCollections.observableArrayList(load.appointments()));
                    medicationNames.clear();
                    for (Medication m : load.medications()) {
                        medicationNames.put(m.getId(), m.getName());
                    }
                    medicationCombo.setItems(FXCollections.observableArrayList(load.medications()));
                    rxItemsTable.refresh();
                },
                this::showError);
    }

    private void onAppointmentSelected(ConsultationAppointmentView appt) {
        this.selectedAppointment = appt;
        this.currentConsultation = null;
        clearForm();

        if (appt == null) {
            patientHeaderLabel.setText("Select an appointment to begin");
            allergiesLabel.setText("");
            statusLabel.setText("");
            setEditorEnabled(false);
            return;
        }

        patientHeaderLabel.setText(appt.patientName() + " — " + appt.doctorName());
        allergiesLabel.setText(appt.allergies() == null || appt.allergies().isBlank()
                ? "Allergies: None recorded"
                : "ALLERGIES: " + appt.allergies());
        statusLabel.setText("Appointment #" + appt.appointmentId() + " · " + appt.status());
        setEditorEnabled(true);

        runner.run(
                () -> {
                    Optional<Consultation> existing =
                            consultationService.findByAppointment(appt.appointmentId());
                    Optional<Prescription> rx = existing.isPresent()
                            ? consultationService.findPrescriptionByConsultation(existing.get().getId())
                            : Optional.empty();
                    List<Consultation> history = consultationService.history(appt.patientId());
                    return new AppointmentDetail(existing, rx, history);
                },
                detail -> {
                    detail.consultation().ifPresent(this::populateConsultation);
                    detail.prescription().ifPresent(p -> currentRxItems.setAll(p.getItems()));
                    List<String> lines = new ArrayList<>();
                    for (Consultation h : detail.history()) {
                        String dt = DateTimeUtil.formatDisplay(h.getStartedAt());
                        String diag = h.getDiagnosis() == null ? "(in progress)" : h.getDiagnosis();
                        lines.add(dt + " — " + diag);
                    }
                    historyList.setItems(FXCollections.observableArrayList(lines));
                },
                this::showError);
    }

    @FXML
    private void handleStartVisit() {
        if (selectedAppointment == null) {
            return;
        }
        int appointmentId = selectedAppointment.appointmentId();
        runner.run(
                () -> consultationService.start(appointmentId),
                c -> {
                    this.currentConsultation = c;
                    statusLabel.setText("Appointment #" + appointmentId + " · IN_PROGRESS");
                    Dialogs.info("Visit Started", "Consultation started successfully.");
                    refresh();
                },
                this::showError);
    }

    @FXML
    private void handleAddTest() {
        String name = testNameField.getText();
        if (name == null || name.isBlank()) {
            Dialogs.error("Missing Test Name", "Enter the name of the test to request.");
            return;
        }
        MedicalTest test = new MedicalTest(0,
                currentConsultation != null ? currentConsultation.getId() : 0,
                name.trim(), TestStatus.REQUESTED, null);
        currentTests.add(test);
        testNameField.clear();
    }

    @FXML
    private void handleRecordTestResult() {
        MedicalTest selected = testsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select Test", "Choose a test from the table first.");
            return;
        }
        TextInputDialog dialog = new TextInputDialog(
                selected.getResult() == null ? "" : selected.getResult());
        dialog.setTitle("Record Test Result");
        dialog.setHeaderText(selected.getTestName());
        dialog.setContentText("Result:");
        Optional<String> entered = dialog.showAndWait();
        if (entered.isEmpty() || entered.get().isBlank()) {
            return;
        }
        String result = entered.get().trim();
        if (selected.getId() <= 0) {
            selected.setStatus(TestStatus.COMPLETED);
            selected.setResult(result);
            testsTable.refresh();
            return;
        }
        runner.run(
                () -> {
                    consultationService.recordTestResult(selected.getId(), result);
                    return null;
                },
                ignored -> {
                    selected.setStatus(TestStatus.COMPLETED);
                    selected.setResult(result);
                    testsTable.refresh();
                },
                this::showError);
    }

    @FXML
    private void handleAddMedication() {
        Medication med = medicationCombo.getValue();
        if (med == null) {
            Dialogs.error("Select Medication", "Choose a medication from the list.");
            return;
        }
        try {
            String dosage = requireText(dosageField.getText(), "Dosage");
            String frequency = requireText(frequencyField.getText(), "Frequency");
            int days = parsePositiveInt(durationField.getText(), "Duration (days)");
            int qty = parsePositiveInt(quantityField.getText(), "Quantity");
            String instructions = instructionsField.getText() == null
                    ? "" : instructionsField.getText().trim();

            for (PrescriptionItem item : currentRxItems) {
                if (item.getMedicationId() == med.getId()) {
                    Dialogs.error("Duplicate Medication",
                            med.getName() + " is already on this prescription.");
                    return;
                }
            }

            currentRxItems.add(new PrescriptionItem(
                    0, 0, med.getId(), dosage, frequency, days, instructions, qty));
            dosageField.clear();
            frequencyField.clear();
            durationField.clear();
            quantityField.clear();
            instructionsField.clear();
        } catch (ValidationException e) {
            Dialogs.error("Invalid Prescription Line", e.getMessage());
        }
    }

    @FXML
    private void handleRemoveMedication() {
        PrescriptionItem selected = rxItemsTable.getSelectionModel().getSelectedItem();
        if (selected != null && selected.getId() <= 0) {
            currentRxItems.remove(selected);
        }
    }

    @FXML
    private void handleSaveDraft() {
        if (selectedAppointment == null) {
            return;
        }
        Consultation draft;
        try {
            draft = buildConsultationFromForm();
        } catch (ValidationException e) {
            Dialogs.error("Invalid Input", e.getMessage());
            return;
        }
        runner.run(
                () -> consultationService.save(draft),
                saved -> {
                    this.currentConsultation = saved;
                    populateConsultation(saved);
                    Dialogs.info("Saved", "Consultation draft saved.");
                },
                this::showError);
    }

    @FXML
    private void handleCompleteVisit() {
        if (selectedAppointment == null) {
            return;
        }
        Consultation consultation;
        try {
            consultation = buildConsultationFromForm();
        } catch (ValidationException e) {
            Dialogs.error("Invalid Input", e.getMessage());
            return;
        }
        if (!Dialogs.confirm("Complete Visit",
                "Complete this visit, send the prescription (if any) to Pharmacy, "
                        + "and generate the consultation invoice?")) {
            return;
        }

        Prescription prescription = null;
        if (!currentRxItems.isEmpty() && currentRxItems.stream().allMatch(i -> i.getId() <= 0)) {
            prescription = new Prescription();
            prescription.setItems(new ArrayList<>(currentRxItems));
        }
        Prescription rxToSave = prescription;

        runner.run(
                () -> consultationFacade.completeVisit(consultation, rxToSave),
                invoiceId -> {
                    Dialogs.info("Visit Completed",
                            "Consultation completed atomically.\nGenerated Invoice #" + invoiceId + ".");
                    clearForm();
                    selectedAppointment = null;
                    currentConsultation = null;
                    setEditorEnabled(false);
                    refresh();
                },
                this::showError);
    }

    private Consultation buildConsultationFromForm() {
        Consultation c = currentConsultation != null ? currentConsultation : new Consultation();
        c.setAppointmentId(selectedAppointment.appointmentId());
        c.setSymptoms(trimOrNull(symptomsArea.getText()));
        c.setDiagnosis(trimOrNull(diagnosisArea.getText()));
        c.setNotes(trimOrNull(notesArea.getText()));
        c.setVitals(new VitalSigns(
                parseOptionalInt(systolicField.getText(), "Systolic"),
                parseOptionalInt(diastolicField.getText(), "Diastolic"),
                parseOptionalInt(heartRateField.getText(), "Heart rate"),
                parseOptionalDouble(temperatureField.getText(), "Temperature"),
                parseOptionalInt(oxygenField.getText(), "Oxygen %")
        ));
        c.setTests(new ArrayList<>(currentTests));
        return c;
    }

    private void populateConsultation(Consultation c) {
        this.currentConsultation = c;
        symptomsArea.setText(c.getSymptoms() == null ? "" : c.getSymptoms());
        diagnosisArea.setText(c.getDiagnosis() == null ? "" : c.getDiagnosis());
        notesArea.setText(c.getNotes() == null ? "" : c.getNotes());
        VitalSigns v = c.getVitals();
        if (v != null) {
            systolicField.setText(v.getSystolic() == null ? "" : String.valueOf(v.getSystolic()));
            diastolicField.setText(v.getDiastolic() == null ? "" : String.valueOf(v.getDiastolic()));
            heartRateField.setText(v.getHeartRate() == null ? "" : String.valueOf(v.getHeartRate()));
            temperatureField.setText(v.getTemperature() == null ? "" : String.valueOf(v.getTemperature()));
            oxygenField.setText(v.getOxygen() == null ? "" : String.valueOf(v.getOxygen()));
        }
        currentTests.setAll(c.getTests());
    }

    private void clearForm() {
        systolicField.clear();
        diastolicField.clear();
        heartRateField.clear();
        temperatureField.clear();
        oxygenField.clear();
        symptomsArea.clear();
        diagnosisArea.clear();
        notesArea.clear();
        testNameField.clear();
        currentTests.clear();
        currentRxItems.clear();
        historyList.getItems().clear();
    }

    private void setEditorEnabled(boolean enabled) {
        startButton.setDisable(!enabled);
        saveDraftButton.setDisable(!enabled);
        completeButton.setDisable(!enabled);
    }

    private void showError(Throwable error) {
        if (error instanceof HospitalException) {
            Dialogs.error("Consultation Error", error.getMessage());
        } else {
            error.printStackTrace();
            Dialogs.error("Unexpected Error", "Could not complete the operation. Please try again.");
        }
    }

    private static String trimOrNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private static String requireText(String text, String label) {
        if (text == null || text.isBlank()) {
            throw new ValidationException(label + " is required.");
        }
        return text.trim();
    }

    private static int parsePositiveInt(String text, String label) {
        try {
            int val = Integer.parseInt(text.trim());
            if (val <= 0) {
                throw new ValidationException(label + " must be greater than zero.");
            }
            return val;
        } catch (ValidationException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ValidationException(label + " must be a whole number.");
        }
    }

    private static Integer parseOptionalInt(String text, String label) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException(label + " must be a whole number.");
        }
    }

    private static Double parseOptionalDouble(String text, String label) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException(label + " must be a number.");
        }
    }
}
