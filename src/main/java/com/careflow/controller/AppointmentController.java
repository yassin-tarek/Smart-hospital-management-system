package com.careflow.controller;

import com.careflow.model.Appointment;
import com.careflow.model.Department;
import com.careflow.model.Doctor;
import com.careflow.model.Patient;
import com.careflow.model.TimeSlot;
import com.careflow.model.enums.AppointmentStatus;
import com.careflow.service.AppointmentService;
import com.careflow.service.DepartmentService;
import com.careflow.service.DoctorService;
import com.careflow.service.PatientService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.ErrorMessages;
import com.careflow.util.Labels;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages appointment scheduling, rescheduling, cancellation, and no-show
 * actions for the Appointments screen.
 */
public class AppointmentController {

    private static final DateTimeFormatter DATE_TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm");

    private record ReferenceData(
            List<Patient> patients,
            List<Doctor> doctors,
            List<Department> departments) { }

    // Filter bar controls
    @FXML private DatePicker filterDatePicker;
    @FXML private ComboBox<Doctor> filterDoctorCombo;
    @FXML private ComboBox<AppointmentStatus> filterStatusCombo;
    @FXML private CheckBox showAllDatesCheck;
    @FXML private Label statusMessageLabel;
    @FXML private Label errorLabel;

    // Appointments table
    @FXML private TableView<Appointment> appointmentTable;
    @FXML private TableColumn<Appointment, String> timeColumn;
    @FXML private TableColumn<Appointment, String> patientColumn;
    @FXML private TableColumn<Appointment, String> doctorColumn;
    @FXML private TableColumn<Appointment, String> statusColumn;
    @FXML private TableColumn<Appointment, String> typeColumn;
    @FXML private TableColumn<Appointment, String> reasonColumn;

    // Booking & rescheduling panel
    @FXML private ComboBox<Patient> patientCombo;
    @FXML private ComboBox<Doctor> doctorCombo;
    @FXML private ComboBox<Department> departmentCombo;
    @FXML private CheckBox anyDoctorInDepartmentCheck;
    @FXML private DatePicker slotDatePicker;
    @FXML private ComboBox<TimeSlot> slotCombo;
    @FXML private TextField rescheduleTimeField;
    @FXML private TextField reasonField;
    @FXML private Button bookButton;
    @FXML private Button rescheduleButton;
    @FXML private Button cancelButton;
    @FXML private Button noShowButton;

    private final AppointmentService appointmentService;
    private final DoctorService doctorService;
    private final PatientService patientService;
    private final DepartmentService departmentService;
    private final BackgroundRunner runner;

    private Map<Integer, String> patientNames = Map.of();
    private Map<Integer, String> doctorNames = Map.of();
    private boolean busy;

    public AppointmentController(
            AppointmentService appointmentService,
            DoctorService doctorService,
            PatientService patientService,
            DepartmentService departmentService,
            BackgroundRunner runner) {

        this.appointmentService = appointmentService;
        this.doctorService = doctorService;
        this.patientService = patientService;
        this.departmentService = departmentService;
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        configureConverters();
        configureColumns();
        configureFilterDefaults();
        configureSelectionListeners();

        hideMessage(errorLabel);
        hideMessage(statusMessageLabel);

        loadReferenceAndAppointments();
    }

    private void configureConverters() {
        StringConverter<LocalDate> isoDate = new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date == null ? "" : date.toString();
            }

            @Override
            public LocalDate fromString(String text) {
                try {
                    return (text == null || text.isBlank())
                            ? null : LocalDate.parse(text.trim());
                } catch (DateTimeParseException e) {
                    return null;
                }
            }
        };

        filterDatePicker.setConverter(isoDate);
        filterDatePicker.setPromptText("yyyy-mm-dd");

        slotDatePicker.setConverter(isoDate);
        slotDatePicker.setPromptText("yyyy-mm-dd");

        patientCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Patient p) {
                return p == null ? "" : p.getFullName() + " (" + p.getCode() + ")";
            }

            @Override
            public Patient fromString(String s) {
                return null;
            }
        });

        StringConverter<Doctor> doctorConverter = new StringConverter<>() {
            @Override
            public String toString(Doctor d) {
                return d == null ? "" : d.getDisplayName();
            }

            @Override
            public Doctor fromString(String s) {
                return null;
            }
        };
        doctorCombo.setConverter(doctorConverter);
        filterDoctorCombo.setConverter(doctorConverter);

        StringConverter<Department> deptConverter = new StringConverter<>() {
            @Override
            public String toString(Department dept) {
                return dept == null ? "" : dept.getName();
            }

            @Override
            public Department fromString(String s) {
                return null;
            }
        };
        departmentCombo.setConverter(deptConverter);

        filterStatusCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(AppointmentStatus status) {
                return status == null ? "All statuses" : Labels.of(status);
            }

            @Override
            public AppointmentStatus fromString(String s) {
                return null;
            }
        });

        slotCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(TimeSlot slot) {
                if (slot == null) {
                    return "";
                }
                String label = slot.getStart().format(TIME_FMT)
                        + " - " + slot.getEnd().format(TIME_FMT);
                return slot.isOccupied() ? label + " (Booked)" : label;
            }

            @Override
            public TimeSlot fromString(String s) {
                return null;
            }
        });
        slotCombo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(TimeSlot item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setDisable(false);
                } else {
                    String label = item.getStart().format(TIME_FMT)
                            + " - " + item.getEnd().format(TIME_FMT);
                    setText(item.isOccupied() ? label + " (Taken)" : label);
                    setDisable(item.isOccupied());
                }
            }
        });
    }

    private void configureColumns() {
        timeColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getStartAt().format(DATE_TIME_FMT)));
        patientColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                patientNames.getOrDefault(
                        cell.getValue().getPatientId(),
                        "Patient #" + cell.getValue().getPatientId())));
        doctorColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                doctorNames.getOrDefault(
                        cell.getValue().getDoctorId(),
                        "Doctor #" + cell.getValue().getDoctorId())));
        statusColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                Labels.of(cell.getValue().getStatus())));
        typeColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().isWalkIn() ? "Walk-in" : "Booked"));
        reasonColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getReason() == null || cell.getValue().getReason().isBlank()
                        ? "-" : cell.getValue().getReason()));

        appointmentTable.setPlaceholder(new Label("No appointments match the current filter."));
    }

    private void configureFilterDefaults() {
        LocalDate today = LocalDate.now();
        filterDatePicker.setValue(today);
        slotDatePicker.setValue(today);

        filterStatusCombo.getItems().clear();
        filterStatusCombo.getItems().add(null);
        filterStatusCombo.getItems().addAll(AppointmentStatus.values());
        filterStatusCombo.setValue(null);

        rescheduleTimeField.setPromptText("HH:mm (e.g. 14:30)");
    }

    private void configureSelectionListeners() {
        appointmentTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldVal, selected) -> {
                    updateActionButtons(selected);
                    if (selected != null) {
                        rescheduleTimeField.setText(
                                selected.getStartAt().toLocalTime().format(TIME_FMT));
                    }
                });

        doctorCombo.valueProperty().addListener((obs, oldVal, doc) -> refreshSlots());
        slotDatePicker.valueProperty().addListener((obs, oldVal, date) -> refreshSlots());
        anyDoctorInDepartmentCheck.selectedProperty().addListener((obs, oldVal, anyDoc) -> {
            departmentCombo.setDisable(!Boolean.TRUE.equals(anyDoc));
            doctorCombo.setDisable(Boolean.TRUE.equals(anyDoc));
            refreshSlots();
        });
        departmentCombo.setDisable(true);
        updateActionButtons(null);
    }

    private void updateActionButtons(Appointment selected) {
        boolean hasSelection = selected != null && !busy;
        boolean isBooked = hasSelection
                && selected.getStatus() == AppointmentStatus.BOOKED;
        rescheduleButton.setDisable(!isBooked);
        cancelButton.setDisable(!isBooked);
        noShowButton.setDisable(!isBooked);
        bookButton.setDisable(busy);
    }

    private void loadReferenceAndAppointments() {
        clearMessages();
        setBusy(true);
        runner.run(
                () -> new ReferenceData(
                        patientService.getAllPatients(),
                        doctorService.getAllDoctors(),
                        departmentService.getAllDepartments()),
                ref -> {
                    List<Patient> activePatients = ref.patients().stream()
                            .filter(Patient::isActive)
                            .toList();
                    patientCombo.setItems(FXCollections.observableArrayList(activePatients));
                    doctorCombo.setItems(FXCollections.observableArrayList(ref.doctors()));
                    departmentCombo.setItems(FXCollections.observableArrayList(ref.departments()));

                    Doctor previousFilterDoctor = filterDoctorCombo.getValue();
                    filterDoctorCombo.getItems().clear();
                    filterDoctorCombo.getItems().add(null);
                    filterDoctorCombo.getItems().addAll(ref.doctors());
                    filterDoctorCombo.setValue(previousFilterDoctor);

                    Map<Integer, String> pMap = new HashMap<>();
                    for (Patient p : ref.patients()) {
                        pMap.put(p.getId(), p.getFullName() + " (" + p.getCode() + ")");
                    }
                    patientNames = pMap;

                    Map<Integer, String> dMap = new HashMap<>();
                    for (Doctor d : ref.doctors()) {
                        dMap.put(d.getId(), d.getDisplayName());
                    }
                    doctorNames = dMap;

                    setBusy(false);
                    refreshAppointments();
                    refreshSlots();
                },
                this::handleError);
    }

    @FXML
    private void handleFilter() {
        refreshAppointments();
    }

    @FXML
    private void handleToday() {
        showAllDatesCheck.setSelected(false);
        filterDatePicker.setValue(LocalDate.now());
        filterDoctorCombo.setValue(null);
        filterStatusCombo.setValue(null);
        refreshAppointments();
    }

    @FXML
    private void handleBook() {
        clearMessages();

        Patient patient = patientCombo.getValue();
        if (patient == null) {
            showError("Select a patient first.");
            return;
        }

        LocalDate date = slotDatePicker.getValue();
        if (date == null) {
            showError("Select an appointment date.");
            return;
        }

        String reason = reasonField.getText();
        boolean useDepartment = Boolean.TRUE.equals(anyDoctorInDepartmentCheck.isSelected());

        if (useDepartment) {
            Department dept = departmentCombo.getValue();
            if (dept == null) {
                showError("Select a department.");
                return;
            }
            TimeSlot chosenSlot = slotCombo.getValue();
            if (chosenSlot == null) {
                showError("Select an available time slot.");
                return;
            }
            LocalDateTime startAt = chosenSlot.getStart();

            setBusy(true);
            runner.run(
                    () -> appointmentService.bookInDepartment(
                            patient.getId(), dept.getId(), startAt, reason),
                    created -> {
                        setBusy(false);
                        reasonField.clear();
                        showStatus("Booked appointment #" + created.getId()
                                + " in " + dept.getName()
                                + " at " + created.getStartAt().format(DATE_TIME_FMT) + ".");
                        refreshAppointments();
                        refreshSlots();
                    },
                    this::handleError);
            return;
        }

        Doctor doctor = doctorCombo.getValue();
        if (doctor == null) {
            showError("Select a doctor (or check Any doctor in department).");
            return;
        }

        TimeSlot chosenSlot = slotCombo.getValue();
        if (chosenSlot == null || chosenSlot.isOccupied()) {
            showError("Select an open time slot.");
            return;
        }

        LocalDateTime startAt = chosenSlot.getStart();
        setBusy(true);
        runner.run(
                () -> appointmentService.book(
                        patient.getId(), doctor.getId(), startAt, reason),
                created -> {
                    setBusy(false);
                    reasonField.clear();
                    showStatus("Booked appointment #" + created.getId()
                            + " at " + created.getStartAt().format(DATE_TIME_FMT) + ".");
                    refreshAppointments();
                    refreshSlots();
                },
                this::handleError);
    }

    @FXML
    private void handleReschedule() {
        clearMessages();
        Appointment selected = appointmentTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("Select an appointment to reschedule.");
            return;
        }

        LocalDate targetDate = slotDatePicker.getValue() != null
                ? slotDatePicker.getValue()
                : selected.getStartAt().toLocalDate();

        LocalTime newTime;
        try {
            String rawTime = rescheduleTimeField.getText();
            if (rawTime == null || rawTime.isBlank()) {
                showError("Enter a new time in HH:mm format (for example, 10:30).");
                return;
            }
            newTime = LocalTime.parse(rawTime.trim(), TIME_FMT);
        } catch (DateTimeParseException e) {
            showError("Enter a valid time in HH:mm format (for example, 10:30).");
            return;
        }

        LocalDateTime newStart = LocalDateTime.of(targetDate, newTime);
        setBusy(true);
        runner.run(
                () -> appointmentService.reschedule(selected.getId(), newStart),
                updated -> {
                    setBusy(false);
                    showStatus("Rescheduled appointment #" + updated.getId()
                            + " to " + updated.getStartAt().format(DATE_TIME_FMT) + ".");
                    refreshAppointments();
                    refreshSlots();
                },
                this::handleError);
    }

    @FXML
    private void handleCancel() {
        clearMessages();
        Appointment selected = appointmentTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("Select an appointment to cancel.");
            return;
        }

        setBusy(true);
        runner.run(
                () -> {
                    appointmentService.cancel(selected.getId());
                    return true;
                },
                done -> {
                    setBusy(false);
                    showStatus("Cancelled appointment #" + selected.getId() + ".");
                    refreshAppointments();
                    refreshSlots();
                },
                this::handleError);
    }

    @FXML
    private void handleMarkNoShow() {
        clearMessages();
        Appointment selected = appointmentTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("Select an appointment to mark as no-show.");
            return;
        }

        setBusy(true);
        runner.run(
                () -> {
                    appointmentService.markNoShow(selected.getId());
                    return true;
                },
                done -> {
                    setBusy(false);
                    showStatus("Marked appointment #" + selected.getId() + " as No show.");
                    refreshAppointments();
                    refreshSlots();
                },
                this::handleError);
    }

    private void refreshAppointments() {
        Doctor docFilter = filterDoctorCombo.getValue();
        AppointmentStatus statusFilter = filterStatusCombo.getValue();
        boolean allDates = Boolean.TRUE.equals(showAllDatesCheck.isSelected());
        LocalDate day = filterDatePicker.getValue() != null
                ? filterDatePicker.getValue()
                : LocalDate.now();

        LocalDateTime from = allDates
                ? LocalDate.of(2000, 1, 1).atStartOfDay()
                : day.atStartOfDay();
        LocalDateTime to = allDates
                ? LocalDate.of(2100, 1, 1).atStartOfDay()
                : day.plusDays(1).atStartOfDay();

        runner.run(
                () -> {
                    List<Appointment> raw = (docFilter != null)
                            ? appointmentService.findByDoctorBetween(
                                    docFilter.getId(), from, to)
                            : appointmentService.findBetween(from, to);

                    if (statusFilter == null) {
                        return raw;
                    }
                    return raw.stream()
                            .filter(a -> a.getStatus() == statusFilter)
                            .toList();
                },
                list -> appointmentTable.setItems(
                        FXCollections.observableArrayList(list)),
                this::handleError);
    }

    private void refreshSlots() {
        slotCombo.getItems().clear();
        LocalDate date = slotDatePicker.getValue();
        if (date == null) {
            return;
        }

        if (Boolean.TRUE.equals(anyDoctorInDepartmentCheck.isSelected())) {
            Department dept = departmentCombo.getValue();
            if (dept == null) {
                return;
            }
            runner.run(
                    () -> {
                        List<Doctor> deptDoctors = doctorService.getAllDoctors().stream()
                                .filter(d -> d.getDepartmentId() == dept.getId())
                                .toList();
                        List<TimeSlot> merged = new ArrayList<>();
                        for (Doctor d : deptDoctors) {
                            for (TimeSlot s : appointmentService.availableSlots(d.getId(), date)) {
                                if (!s.isOccupied()) {
                                    merged.add(s);
                                }
                            }
                        }
                        return merged;
                    },
                    slots -> slotCombo.setItems(FXCollections.observableArrayList(slots)),
                    this::handleError);
            return;
        }

        Doctor doctor = doctorCombo.getValue();
        if (doctor == null) {
            return;
        }

        runner.run(
                () -> appointmentService.availableSlots(doctor.getId(), date),
                slots -> {
                    List<TimeSlot> openSlots = slots.stream()
                            .filter(s -> !s.isOccupied())
                            .toList();
                    slotCombo.setItems(FXCollections.observableArrayList(openSlots));
                },
                this::handleError);
    }

    private void handleError(Throwable error) {
        setBusy(false);
        showError(ErrorMessages.of(error));
    }

    private void setBusy(boolean value) {
        busy = value;
        updateActionButtons(appointmentTable.getSelectionModel().getSelectedItem());
    }

    private void clearMessages() {
        hideMessage(errorLabel);
        hideMessage(statusMessageLabel);
    }

    private void showError(String msg) {
        errorLabel.setText(msg);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void showStatus(String msg) {
        statusMessageLabel.setText(msg);
        statusMessageLabel.setVisible(true);
        statusMessageLabel.setManaged(true);
    }

    private static void hideMessage(Label label) {
        label.setText("");
        label.setVisible(false);
        label.setManaged(false);
    }
}
