package com.careflow.controller;

import com.careflow.model.Department;
import com.careflow.model.Doctor;
import com.careflow.model.DoctorSchedule;
import com.careflow.model.User;
import com.careflow.model.enums.Role;
import com.careflow.service.DepartmentService;
import com.careflow.service.DoctorService;
import com.careflow.service.UserService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.Dialogs;
import com.careflow.util.ErrorMessages;
import com.careflow.util.Money;
import com.careflow.util.TableStyles;
import com.careflow.util.Validator;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The doctors part of the Administration screen: doctor profiles,
 * departments and weekly working hours (three tabs, one controller).
 * It reads the forms, calls the services on a worker thread and shows the
 * result. The rules themselves live in the services and the model classes.
 */
public class DoctorController {

    /** Everything the three tabs need, loaded together. */
    private record Reference(
            List<User> users, List<Department> departments, List<Doctor> doctors) { }

    private static final DateTimeFormatter TIME_INPUT =
            DateTimeFormatter.ofPattern("H:mm");

    // ----- Doctors tab -----
    @FXML private TextField doctorSearchField;
    @FXML private CheckBox showInactiveDoctorsCheck;
    @FXML private TableView<Doctor> doctorTable;
    @FXML private TableColumn<Doctor, String> doctorNameColumn;
    @FXML private TableColumn<Doctor, String> doctorDepartmentColumn;
    @FXML private TableColumn<Doctor, String> doctorSpecialtyColumn;
    @FXML private TableColumn<Doctor, String> doctorFeeColumn;
    @FXML private TableColumn<Doctor, Number> doctorSlotColumn;
    @FXML private TableColumn<Doctor, String> doctorPhoneColumn;
    @FXML private TableColumn<Doctor, String> doctorStatusColumn;
    @FXML private Label doctorFormTitle;
    @FXML private Label doctorErrorLabel;
    @FXML private ComboBox<User> accountCombo;
    @FXML private ComboBox<Department> doctorDepartmentCombo;
    @FXML private TextField doctorPhoneField;
    @FXML private TextField specialtyField;
    @FXML private TextField feeField;
    @FXML private Spinner<Integer> slotSpinner;
    @FXML private Button saveDoctorButton;
    @FXML private Button deactivateDoctorButton;

    // ----- Departments tab -----
    @FXML private TableView<Department> departmentTable;
    @FXML private TableColumn<Department, String> departmentNameColumn;
    @FXML private TableColumn<Department, String> departmentDescriptionColumn;
    @FXML private TableColumn<Department, String> departmentStatusColumn;
    @FXML private CheckBox showInactiveDepartmentsCheck;
    @FXML private Label departmentFormTitle;
    @FXML private Label departmentErrorLabel;
    @FXML private TextField departmentNameField;
    @FXML private TextField departmentDescriptionField;
    @FXML private Button saveDepartmentButton;
    @FXML private Button deactivateDepartmentButton;

    // ----- Working hours tab -----
    @FXML private ComboBox<Doctor> scheduleDoctorCombo;
    @FXML private TableView<DoctorSchedule> scheduleTable;
    @FXML private TableColumn<DoctorSchedule, String> scheduleDayColumn;
    @FXML private TableColumn<DoctorSchedule, String> scheduleFromColumn;
    @FXML private TableColumn<DoctorSchedule, String> scheduleToColumn;
    @FXML private ComboBox<DayOfWeek> dayCombo;
    @FXML private TextField fromField;
    @FXML private TextField toField;
    @FXML private Label scheduleMessageLabel;
    @FXML private Button addPeriodButton;
    @FXML private Button removePeriodButton;
    @FXML private Button saveScheduleButton;

    private final DoctorService doctorService;
    private final DepartmentService departmentService;
    private final UserService userService;
    private final BackgroundRunner runner;

    private List<User> users = List.of();
    private List<Department> departments = List.of();
    private List<Doctor> doctors = List.of();
    private Map<Integer, String> departmentNames = Map.of();

    private Doctor editingDoctor;           // null = the form is in "new" mode
    private Department editingDepartment;   // null = the form is in "new" mode

    // The working copy of one doctor's periods, saved with one button.
    private final ObservableList<DoctorSchedule> periods =
            FXCollections.observableArrayList();

    public DoctorController(
            DoctorService doctorService,
            DepartmentService departmentService,
            UserService userService,
            BackgroundRunner runner) {

        this.doctorService = doctorService;
        this.departmentService = departmentService;
        this.userService = userService;
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        initializeDoctorsTab();
        initializeDepartmentsTab();
        initializeScheduleTab();
        refreshAll();
    }

    // =====================================================================
    // Loading
    // =====================================================================

    private void refreshAll() {
        runner.run(
                () -> new Reference(
                        userService.findAll(),
                        departmentService.getAllDepartments(),
                        doctorService.getAllDoctors()),
                this::applyReference,
                error -> Dialogs.error("Cannot load data", ErrorMessages.of(error)));
    }

    private void applyReference(Reference reference) {

        users = reference.users();
        departments = reference.departments();
        doctors = reference.doctors();

        Map<Integer, String> names = new HashMap<>();
        for (Department department : departments) {
            names.put(department.getId(), department.getName());
        }
        departmentNames = names;

        applyDoctorFilter();
        applyDepartmentFilter();
        refreshDepartmentChoices();
        refreshScheduleDoctors();

        if (editingDoctor == null) {
            accountCombo.setItems(
                    FXCollections.observableArrayList(candidateAccounts()));
        }
    }

    // Doctor-role accounts that are active and have no profile yet.
    private List<User> candidateAccounts() {

        Set<Integer> linked = doctors.stream()
                .map(Doctor::getUserId)
                .collect(Collectors.toSet());

        return users.stream()
                .filter(user -> user.getRole() == Role.DOCTOR)
                .filter(User::isActive)
                .filter(user -> !linked.contains(user.getId()))
                .toList();
    }

    // =====================================================================
    // Doctors tab
    // =====================================================================

    private void initializeDoctorsTab() {

        doctorNameColumn.setCellValueFactory(
                cell -> text(cell.getValue().getFullName()));
        doctorDepartmentColumn.setCellValueFactory(
                cell -> text(departmentNames.getOrDefault(
                        cell.getValue().getDepartmentId(), "Unknown")));
        doctorSpecialtyColumn.setCellValueFactory(
                cell -> text(cell.getValue().getSpecialty()));
        doctorFeeColumn.setCellValueFactory(
                cell -> text(Money.format(cell.getValue().getConsultationFee())));
        doctorSlotColumn.setCellValueFactory(
                cell -> new SimpleIntegerProperty(cell.getValue().getSlotMinutes()));
        doctorPhoneColumn.setCellValueFactory(
                cell -> text(cell.getValue().getPhone()));
        doctorStatusColumn.setCellValueFactory(
                cell -> text(cell.getValue().isActive() ? "Active" : "Inactive"));

        doctorTable.setPlaceholder(new Label("No doctors to show."));
        TableStyles.dimRows(doctorTable, doctor -> !doctor.isActive());

        doctorTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> {
                    if (selected != null) {
                        fillDoctorForm(selected);
                    }
                });

        doctorSearchField.textProperty().addListener(
                (observable, previous, text) -> applyDoctorFilter());
        showInactiveDoctorsCheck.selectedProperty().addListener(
                (observable, previous, selected) -> applyDoctorFilter());

        accountCombo.setConverter(converter(
                user -> user.getFullName() + " (" + user.getUsername() + ")"));
        doctorDepartmentCombo.setConverter(converter(Department::getName));

        slotSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(5, 120, 30, 5));
        slotSpinner.setEditable(true);

        showNewDoctorMode();
    }

    private void applyDoctorFilter() {

        String keyword = doctorSearchField.getText() == null
                ? "" : doctorSearchField.getText().trim().toLowerCase();
        boolean showInactive = showInactiveDoctorsCheck.isSelected();

        List<Doctor> visible = doctors.stream()
                .filter(doctor -> showInactive || doctor.isActive())
                .filter(doctor -> keyword.isEmpty()
                        || doctor.getFullName().toLowerCase().contains(keyword)
                        || doctor.getSpecialty().toLowerCase().contains(keyword)
                        || doctor.getPhone().contains(keyword)
                        || departmentNames.getOrDefault(doctor.getDepartmentId(), "")
                                .toLowerCase().contains(keyword))
                .toList();

        doctorTable.setItems(FXCollections.observableArrayList(visible));
    }

    @FXML
    private void handleNewDoctor() {
        doctorTable.getSelectionModel().clearSelection();
        showNewDoctorMode();
    }

    private void showNewDoctorMode() {

        editingDoctor = null;
        doctorFormTitle.setText("New doctor");
        hideDoctorError();

        accountCombo.setItems(FXCollections.observableArrayList(candidateAccounts()));
        accountCombo.setValue(null);
        accountCombo.setDisable(false);

        doctorDepartmentCombo.setValue(null);
        doctorPhoneField.clear();
        specialtyField.clear();
        feeField.clear();
        slotSpinner.getValueFactory().setValue(30);

        saveDoctorButton.setDisable(false);
        deactivateDoctorButton.setDisable(true);
    }

    private void fillDoctorForm(Doctor doctor) {

        editingDoctor = doctor;
        doctorFormTitle.setText("Edit doctor");
        hideDoctorError();

        // The login account of an existing doctor cannot be changed.
        User account = users.stream()
                .filter(user -> user.getId() == doctor.getUserId())
                .findFirst().orElse(null);
        accountCombo.setItems(account == null
                ? FXCollections.observableArrayList()
                : FXCollections.observableArrayList(account));
        accountCombo.setValue(account);
        accountCombo.setDisable(true);

        refreshDepartmentChoices();
        selectDepartment(doctor.getDepartmentId());

        doctorPhoneField.setText(doctor.getPhone());
        specialtyField.setText(doctor.getSpecialty());
        feeField.setText(Money.plain(doctor.getConsultationFee()));
        slotSpinner.getValueFactory().setValue(doctor.getSlotMinutes());

        // The service refuses to change an inactive doctor.
        saveDoctorButton.setDisable(!doctor.isActive());
        deactivateDoctorButton.setDisable(!doctor.isActive());
    }

    @FXML
    private void handleSaveDoctor() {

        hideDoctorError();

        User account = accountCombo.getValue();
        Department department = doctorDepartmentCombo.getValue();

        if (editingDoctor == null && account == null) {
            showDoctorError("Choose the doctor's login account.");
            return;
        }
        if (department == null) {
            showDoctorError("Choose a department.");
            return;
        }
        if (!Validator.isPhone(doctorPhoneField.getText())) {
            showDoctorError("Enter a valid phone number (7 to 15 digits).");
            return;
        }

        Doctor doctor;
        try {
            long fee = Money.parse(feeField.getText());
            int slotMinutes = readSlotMinutes();
            String phone = doctorPhoneField.getText().trim();
            String specialty = specialtyField.getText();

            doctor = editingDoctor == null
                    ? new Doctor(account.getId(), account.getFullName(), phone,
                            department.getId(), specialty, fee, slotMinutes)
                    : new Doctor(editingDoctor.getId(), editingDoctor.getUserId(),
                            editingDoctor.getFullName(), phone, department.getId(),
                            specialty, fee, slotMinutes, editingDoctor.isActive());
        } catch (IllegalArgumentException e) {
            showDoctorError(e.getMessage());
            return;
        }

        boolean isNew = editingDoctor == null;
        saveDoctorButton.setDisable(true);

        runner.run(
                () -> {
                    if (isNew) {
                        doctorService.registerDoctor(doctor);
                    } else if (!doctorService.updateDoctor(doctor)) {
                        throw new IllegalStateException(
                                "This doctor no longer exists.");
                    }
                    return true;
                },
                saved -> {
                    refreshAll();
                    showNewDoctorMode();
                },
                error -> {
                    saveDoctorButton.setDisable(false);
                    showDoctorError(ErrorMessages.of(error));
                });
    }

    @FXML
    private void handleDeactivateDoctor() {

        Doctor doctor = editingDoctor;
        if (doctor == null || !doctor.isActive()) {
            return;
        }

        boolean confirmed = Dialogs.confirm("Deactivate doctor",
                "Deactivate " + doctor.getFullName() + "?\n"
                        + "Existing records are kept, but new appointments "
                        + "cannot be booked with this doctor.");
        if (!confirmed) {
            return;
        }

        runner.run(
                () -> doctorService.deactivateDoctor(doctor.getId()),
                done -> {
                    refreshAll();
                    showNewDoctorMode();
                },
                error -> showDoctorError(ErrorMessages.of(error)));
    }

    // The editor text is read directly, because a typed value is only
    // committed to the spinner when it loses focus.
    private int readSlotMinutes() {
        try {
            return Integer.parseInt(slotSpinner.getEditor().getText().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "Appointment length must be a whole number of minutes.");
        }
    }

    private void showDoctorError(String message) {
        doctorErrorLabel.setText(message);
        doctorErrorLabel.setVisible(true);
        doctorErrorLabel.setManaged(true);
    }

    private void hideDoctorError() {
        doctorErrorLabel.setText("");
        doctorErrorLabel.setVisible(false);
        doctorErrorLabel.setManaged(false);
    }

    // =====================================================================
    // Departments tab
    // =====================================================================

    private void initializeDepartmentsTab() {

        departmentNameColumn.setCellValueFactory(
                cell -> text(cell.getValue().getName()));
        departmentDescriptionColumn.setCellValueFactory(
                cell -> text(cell.getValue().getDescription() == null
                        ? "-" : cell.getValue().getDescription()));
        departmentStatusColumn.setCellValueFactory(
                cell -> text(cell.getValue().isActive() ? "Active" : "Inactive"));

        departmentTable.setPlaceholder(new Label("No departments to show."));
        TableStyles.dimRows(departmentTable, department -> !department.isActive());

        departmentTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> {
                    if (selected != null) {
                        fillDepartmentForm(selected);
                    }
                });

        showInactiveDepartmentsCheck.selectedProperty().addListener(
                (observable, previous, selected) -> applyDepartmentFilter());

        showNewDepartmentMode();
    }

    private void applyDepartmentFilter() {

        boolean showInactive = showInactiveDepartmentsCheck.isSelected();

        departmentTable.setItems(FXCollections.observableArrayList(
                departments.stream()
                        .filter(department -> showInactive || department.isActive())
                        .toList()));
    }

    @FXML
    private void handleNewDepartment() {
        departmentTable.getSelectionModel().clearSelection();
        showNewDepartmentMode();
    }

    private void showNewDepartmentMode() {

        editingDepartment = null;
        departmentFormTitle.setText("New department");
        hideDepartmentError();

        departmentNameField.clear();
        departmentDescriptionField.clear();

        saveDepartmentButton.setDisable(false);
        deactivateDepartmentButton.setDisable(true);
    }

    private void fillDepartmentForm(Department department) {

        editingDepartment = department;
        departmentFormTitle.setText("Edit department");
        hideDepartmentError();

        departmentNameField.setText(department.getName());
        departmentDescriptionField.setText(department.getDescription());

        saveDepartmentButton.setDisable(!department.isActive());
        deactivateDepartmentButton.setDisable(!department.isActive());
    }

    @FXML
    private void handleSaveDepartment() {

        hideDepartmentError();

        String description = departmentDescriptionField.getText();
        if (description != null && description.isBlank()) {
            description = null;
        }

        Department department;
        try {
            department = editingDepartment == null
                    ? new Department(departmentNameField.getText(), description)
                    : new Department(editingDepartment.getId(),
                            departmentNameField.getText(), description,
                            editingDepartment.isActive());
        } catch (IllegalArgumentException e) {
            showDepartmentError(e.getMessage());
            return;
        }

        boolean isNew = editingDepartment == null;
        saveDepartmentButton.setDisable(true);

        runner.run(
                () -> {
                    if (isNew) {
                        departmentService.registerDepartment(department);
                    } else if (!departmentService.updateDepartment(department)) {
                        throw new IllegalStateException(
                                "This department no longer exists.");
                    }
                    return true;
                },
                saved -> {
                    refreshAll();
                    showNewDepartmentMode();
                },
                error -> {
                    saveDepartmentButton.setDisable(false);
                    showDepartmentError(duplicateAware(error,
                            "A department with this name already exists."));
                });
    }

    @FXML
    private void handleDeactivateDepartment() {

        Department department = editingDepartment;
        if (department == null || !department.isActive()) {
            return;
        }

        boolean confirmed = Dialogs.confirm("Deactivate department",
                "Deactivate " + department.getName() + "?");
        if (!confirmed) {
            return;
        }

        runner.run(
                () -> departmentService.deactivateDepartment(department.getId()),
                done -> {
                    refreshAll();
                    showNewDepartmentMode();
                },
                error -> showDepartmentError(ErrorMessages.of(error)));
    }

    private void showDepartmentError(String message) {
        departmentErrorLabel.setText(message);
        departmentErrorLabel.setVisible(true);
        departmentErrorLabel.setManaged(true);
    }

    private void hideDepartmentError() {
        departmentErrorLabel.setText("");
        departmentErrorLabel.setVisible(false);
        departmentErrorLabel.setManaged(false);
    }

    // Combo boxes for departments list active ones, plus the one in use.
    private void refreshDepartmentChoices() {

        Department selected = doctorDepartmentCombo.getValue();
        int selectedId = selected == null ? -1 : selected.getId();

        List<Department> choices = new ArrayList<>(
                departments.stream().filter(Department::isActive).toList());

        // A doctor of a deactivated department must still show it.
        departments.stream()
                .filter(department -> department.getId() == selectedId
                        && !department.isActive())
                .findFirst()
                .ifPresent(choices::add);

        doctorDepartmentCombo.setItems(FXCollections.observableArrayList(choices));
        selectDepartment(selectedId);
    }

    private void selectDepartment(int departmentId) {
        doctorDepartmentCombo.getItems().stream()
                .filter(department -> department.getId() == departmentId)
                .findFirst()
                .ifPresentOrElse(doctorDepartmentCombo::setValue,
                        () -> doctorDepartmentCombo.setValue(null));
    }

    // =====================================================================
    // Working hours tab
    // =====================================================================

    private void initializeScheduleTab() {

        scheduleDoctorCombo.setConverter(converter(
                doctor -> doctor.getFullName() + " - " + doctor.getSpecialty()));

        dayCombo.setItems(FXCollections.observableArrayList(DayOfWeek.values()));
        dayCombo.setConverter(converter(
                day -> day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)));
        dayCombo.setValue(DayOfWeek.MONDAY);

        scheduleDayColumn.setCellValueFactory(cell -> text(
                cell.getValue().getDayOfWeek()
                        .getDisplayName(TextStyle.FULL, Locale.ENGLISH)));
        scheduleFromColumn.setCellValueFactory(
                cell -> text(cell.getValue().getStartTime().toString()));
        scheduleToColumn.setCellValueFactory(
                cell -> text(cell.getValue().getEndTime().toString()));

        scheduleTable.setItems(periods);
        scheduleTable.setPlaceholder(new Label("No working hours. Choose a doctor and add periods."));

        scheduleDoctorCombo.valueProperty().addListener(
                (observable, previous, doctor) -> {
                    boolean sameDoctor = previous != null && doctor != null
                            && previous.getId() == doctor.getId();
                    if (!sameDoctor) {
                        loadSchedule(doctor);
                    }
                });

        scheduleTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) ->
                        removePeriodButton.setDisable(selected == null));

        removePeriodButton.setDisable(true);
        setScheduleControlsDisabled(true);
        hideScheduleMessage();
    }

    private void refreshScheduleDoctors() {

        Doctor selected = scheduleDoctorCombo.getValue();
        int selectedId = selected == null ? -1 : selected.getId();

        List<Doctor> active = doctors.stream().filter(Doctor::isActive).toList();
        scheduleDoctorCombo.setItems(FXCollections.observableArrayList(active));

        active.stream()
                .filter(doctor -> doctor.getId() == selectedId)
                .findFirst()
                .ifPresent(scheduleDoctorCombo::setValue);
    }

    private void loadSchedule(Doctor doctor) {

        periods.clear();
        hideScheduleMessage();
        setScheduleControlsDisabled(doctor == null);

        if (doctor == null) {
            return;
        }

        runner.run(
                () -> doctorService.getSchedule(doctor.getId()),
                loaded -> {
                    Doctor current = scheduleDoctorCombo.getValue();
                    if (current != null && current.getId() == doctor.getId()) {
                        periods.setAll(loaded);
                    }
                },
                error -> showScheduleMessage(ErrorMessages.of(error), true));
    }

    @FXML
    private void handleAddPeriod() {

        Doctor doctor = scheduleDoctorCombo.getValue();
        if (doctor == null) {
            return;
        }

        DoctorSchedule period;
        try {
            period = new DoctorSchedule(doctor.getId(), dayCombo.getValue(),
                    parseTime(fromField.getText()), parseTime(toField.getText()));
        } catch (IllegalArgumentException e) {
            showScheduleMessage(e.getMessage(), true);
            return;
        }

        for (DoctorSchedule existing : periods) {
            if (existing.overlaps(period)) {
                showScheduleMessage("This overlaps with " + existing + ".", true);
                return;
            }
        }

        periods.add(period);
        FXCollections.sort(periods, Comparator
                .comparing(DoctorSchedule::getDayOfWeek)
                .thenComparing(DoctorSchedule::getStartTime));

        fromField.clear();
        toField.clear();
        showScheduleMessage(
                "Period added. Press \"Save schedule\" to keep the changes.", false);
    }

    @FXML
    private void handleRemovePeriod() {

        DoctorSchedule selected = scheduleTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            periods.remove(selected);
            showScheduleMessage(
                    "Period removed. Press \"Save schedule\" to keep the changes.", false);
        }
    }

    @FXML
    private void handleSaveSchedule() {

        Doctor doctor = scheduleDoctorCombo.getValue();
        if (doctor == null) {
            return;
        }

        List<DoctorSchedule> copy = new ArrayList<>(periods);
        saveScheduleButton.setDisable(true);

        runner.run(
                () -> doctorService.setSchedule(doctor.getId(), copy),
                saved -> {
                    saveScheduleButton.setDisable(false);
                    periods.setAll(saved);
                    showScheduleMessage("Schedule saved.", false);
                },
                error -> {
                    saveScheduleButton.setDisable(false);
                    showScheduleMessage(ErrorMessages.of(error), true);
                });
    }

    private static LocalTime parseTime(String text) {
        try {
            return LocalTime.parse(text == null ? "" : text.trim(), TIME_INPUT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(
                    "Enter times as hours and minutes, for example 09:00.");
        }
    }

    private void setScheduleControlsDisabled(boolean disabled) {
        dayCombo.setDisable(disabled);
        fromField.setDisable(disabled);
        toField.setDisable(disabled);
        addPeriodButton.setDisable(disabled);
        saveScheduleButton.setDisable(disabled);
    }

    private void showScheduleMessage(String message, boolean isError) {
        scheduleMessageLabel.setText(message);
        scheduleMessageLabel.getStyleClass().removeAll("error-label", "success-label");
        scheduleMessageLabel.getStyleClass().add(isError ? "error-label" : "success-label");
        scheduleMessageLabel.setVisible(true);
        scheduleMessageLabel.setManaged(true);
    }

    private void hideScheduleMessage() {
        scheduleMessageLabel.setText("");
        scheduleMessageLabel.setVisible(false);
        scheduleMessageLabel.setManaged(false);
    }

    // =====================================================================
    // Small helpers
    // =====================================================================

    private static SimpleStringProperty text(String value) {
        return new SimpleStringProperty(value);
    }

    private static <T> StringConverter<T> converter(Function<T, String> toText) {
        return new StringConverter<>() {
            @Override
            public String toString(T item) {
                return item == null ? "" : toText.apply(item);
            }

            @Override
            public T fromString(String text) {
                return null;   // these boxes are never typed into
            }
        };
    }

    private static String duplicateAware(Throwable error, String duplicateMessage) {
        return com.careflow.database.TransactionManager.isConstraintViolation(error)
                ? duplicateMessage
                : ErrorMessages.of(error);
    }
}
