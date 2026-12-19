package com.careflow.controller;

import com.careflow.model.User;
import com.careflow.model.enums.Permission;
import com.careflow.model.enums.Role;
import com.careflow.service.UserService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.Dialogs;
import com.careflow.util.ErrorMessages;
import com.careflow.util.Labels;
import com.careflow.util.TableStyles;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The accounts part of the Administration screen: staff accounts, what each
 * role may do, and system settings (three tabs, one controller).
 * It only reads the forms and shows results. The lock-out protections
 * (cannot deactivate yourself, keep one administrator) live in UserService.
 */
public class UserController {

    // ----- Accounts tab -----
    @FXML private TableView<User> userTable;
    @FXML private TableColumn<User, String> usernameColumn;
    @FXML private TableColumn<User, String> fullNameColumn;
    @FXML private TableColumn<User, String> roleColumn;
    @FXML private TableColumn<User, String> userStatusColumn;
    @FXML private TableColumn<User, String> createdColumn;
    @FXML private Label userFormTitle;
    @FXML private Label userErrorLabel;
    @FXML private Label passwordHintLabel;
    @FXML private TextField usernameField;
    @FXML private TextField userFullNameField;
    @FXML private ComboBox<Role> roleCombo;
    @FXML private PasswordField passwordField;
    @FXML private Button saveUserButton;
    @FXML private Button toggleActiveButton;

    // ----- Role permissions tab -----
    @FXML private ComboBox<Role> permissionRoleCombo;
    @FXML private VBox permissionBox;
    @FXML private Label permissionMessageLabel;
    @FXML private Button savePermissionsButton;

    // ----- Settings tab -----
    @FXML private TextField maxMissedCallsField;
    @FXML private Label settingsMessageLabel;
    @FXML private Button saveSettingsButton;

    private final UserService userService;
    private final BackgroundRunner runner;

    private final Map<Permission, CheckBox> permissionBoxes =
            new EnumMap<>(Permission.class);

    private User editingUser;   // null = the form is in "new" mode

    public UserController(UserService userService, BackgroundRunner runner) {
        this.userService = userService;
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        initializeAccountsTab();
        initializePermissionsTab();
        initializeSettingsTab();
    }

    // =====================================================================
    // Accounts tab
    // =====================================================================

    private void initializeAccountsTab() {

        usernameColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(cell.getValue().getUsername()));
        fullNameColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(cell.getValue().getFullName()));
        roleColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(Labels.of(cell.getValue().getRole())));
        userStatusColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(
                        cell.getValue().isActive() ? "Active" : "Inactive"));
        createdColumn.setCellValueFactory(
                cell -> new SimpleStringProperty(
                        cell.getValue().getCreatedAt().toLocalDate().toString()));

        userTable.setPlaceholder(new Label("No accounts to show."));
        TableStyles.dimRows(userTable, user -> !user.isActive());

        userTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> {
                    if (selected != null) {
                        fillUserForm(selected);
                    }
                });

        roleCombo.setItems(FXCollections.observableArrayList(Role.values()));
        roleCombo.setConverter(roleConverter());

        showNewUserMode();
        loadUsers();
    }

    private void loadUsers() {
        runner.run(
                userService::findAll,
                users -> userTable.setItems(FXCollections.observableArrayList(users)),
                error -> Dialogs.error("Cannot load accounts", ErrorMessages.of(error)));
    }

    @FXML
    private void handleNewUser() {
        userTable.getSelectionModel().clearSelection();
        showNewUserMode();
    }

    private void showNewUserMode() {

        editingUser = null;
        userFormTitle.setText("New account");
        hideUserError();

        usernameField.clear();
        usernameField.setDisable(false);
        userFullNameField.clear();
        roleCombo.setValue(null);
        passwordField.clear();
        passwordHintLabel.setText("Required for a new account (at least 6 characters).");

        saveUserButton.setDisable(false);
        toggleActiveButton.setText("Deactivate");
        toggleActiveButton.setDisable(true);
    }

    private void fillUserForm(User user) {

        editingUser = user;
        userFormTitle.setText("Edit account");
        hideUserError();

        usernameField.setText(user.getUsername());
        usernameField.setDisable(true);   // a username never changes
        userFullNameField.setText(user.getFullName());
        roleCombo.setValue(user.getRole());
        passwordField.clear();
        passwordHintLabel.setText("Leave empty to keep the current password.");

        saveUserButton.setDisable(false);
        toggleActiveButton.setText(user.isActive() ? "Deactivate" : "Activate");
        toggleActiveButton.setDisable(false);
    }

    @FXML
    private void handleSaveUser() {

        hideUserError();

        String username = usernameField.getText();
        String fullName = userFullNameField.getText();
        Role role = roleCombo.getValue();
        String password = passwordField.getText();

        User existing = editingUser;
        saveUserButton.setDisable(true);

        // Password hashing is slow on purpose, so this runs off the UI thread.
        runner.run(
                () -> {
                    if (existing == null) {
                        userService.create(username, password, fullName, role);
                    } else {
                        userService.update(existing.getId(), fullName, role);
                        if (password != null && !password.isEmpty()) {
                            userService.resetPassword(existing.getId(), password);
                        }
                    }
                    return true;
                },
                saved -> {
                    loadUsers();
                    showNewUserMode();
                },
                error -> {
                    saveUserButton.setDisable(false);
                    showUserError(ErrorMessages.of(error));
                });
    }

    @FXML
    private void handleToggleActive() {

        User user = editingUser;
        if (user == null) {
            return;
        }

        boolean activate = !user.isActive();

        if (!activate) {
            boolean confirmed = Dialogs.confirm("Deactivate account",
                    "Deactivate " + user.getUsername() + "?\n"
                            + "They will no longer be able to log in.");
            if (!confirmed) {
                return;
            }
        }

        runner.run(
                () -> {
                    userService.setActive(user.getId(), activate);
                    return true;
                },
                done -> {
                    loadUsers();
                    showNewUserMode();
                },
                error -> showUserError(ErrorMessages.of(error)));
    }

    private void showUserError(String message) {
        userErrorLabel.setText(message);
        userErrorLabel.setVisible(true);
        userErrorLabel.setManaged(true);
    }

    private void hideUserError() {
        userErrorLabel.setText("");
        userErrorLabel.setVisible(false);
        userErrorLabel.setManaged(false);
    }

    // =====================================================================
    // Role permissions tab
    // =====================================================================

    private void initializePermissionsTab() {

        for (Permission permission : Permission.values()) {
            CheckBox box = new CheckBox(describe(permission));
            box.setAccessibleText(describe(permission));
            permissionBoxes.put(permission, box);
            permissionBox.getChildren().add(box);
        }

        permissionRoleCombo.setItems(FXCollections.observableArrayList(Role.values()));
        permissionRoleCombo.setConverter(roleConverter());
        permissionRoleCombo.valueProperty().addListener(
                (observable, previous, role) -> loadPermissions(role));

        savePermissionsButton.setDisable(true);
        setPermissionBoxesDisabled(true);
        hidePermissionMessage();
    }

    private void loadPermissions(Role role) {

        hidePermissionMessage();
        savePermissionsButton.setDisable(role == null);
        setPermissionBoxesDisabled(role == null);

        if (role == null) {
            return;
        }

        runner.run(
                () -> userService.getPermissions(role),
                granted -> {
                    if (permissionRoleCombo.getValue() != role) {
                        return;   // the user already picked another role
                    }
                    for (Permission permission : Permission.values()) {
                        permissionBoxes.get(permission)
                                .setSelected(granted.contains(permission));
                    }
                    // The administrator role must always keep this one.
                    CheckBox adminBox = permissionBoxes.get(Permission.ADMIN_MANAGE);
                    adminBox.setDisable(role == Role.ADMIN);
                    if (role == Role.ADMIN) {
                        adminBox.setSelected(true);
                    }
                },
                error -> showPermissionMessage(ErrorMessages.of(error), true));
    }

    @FXML
    private void handleSavePermissions() {

        Role role = permissionRoleCombo.getValue();
        if (role == null) {
            return;
        }

        Set<Permission> chosen = EnumSet.noneOf(Permission.class);
        permissionBoxes.forEach((permission, box) -> {
            if (box.isSelected()) {
                chosen.add(permission);
            }
        });

        savePermissionsButton.setDisable(true);

        runner.run(
                () -> {
                    userService.setPermissions(role, chosen);
                    return true;
                },
                saved -> {
                    savePermissionsButton.setDisable(false);
                    showPermissionMessage("Saved. People with this role get the "
                            + "change the next time they log in.", false);
                },
                error -> {
                    savePermissionsButton.setDisable(false);
                    showPermissionMessage(ErrorMessages.of(error), true);
                });
    }

    private void setPermissionBoxesDisabled(boolean disabled) {
        permissionBoxes.values().forEach(box -> box.setDisable(disabled));
    }

    private void showPermissionMessage(String message, boolean isError) {
        show(permissionMessageLabel, message, isError);
    }

    private void hidePermissionMessage() {
        hide(permissionMessageLabel);
    }

    private static String describe(Permission permission) {
        return switch (permission) {
            case PATIENT_MANAGE -> "Register, edit and search patients";
            case APPOINTMENT_MANAGE -> "Book, reschedule and cancel appointments";
            case QUEUE_MANAGE -> "Check patients in and manage the queue";
            case QUEUE_CALL -> "Call the next patient";
            case CONSULTATION_MANAGE -> "Run consultations and write prescriptions";
            case PHARMACY_MANAGE -> "Dispense medication and manage stock";
            case BILLING_MANAGE -> "Create invoices and record payments";
            case REPORT_VIEW -> "View reports";
            case ADMIN_MANAGE -> "Administration (accounts, doctors, settings)";
        };
    }

    // =====================================================================
    // Settings tab
    // =====================================================================

    private void initializeSettingsTab() {

        hide(settingsMessageLabel);

        runner.run(
                userService::getMaxMissedCalls,
                value -> maxMissedCallsField.setText(String.valueOf(value)),
                error -> show(settingsMessageLabel, ErrorMessages.of(error), true));
    }

    @FXML
    private void handleSaveSettings() {

        int value;
        try {
            value = Integer.parseInt(maxMissedCallsField.getText().trim());
        } catch (NumberFormatException e) {
            show(settingsMessageLabel, "Enter a whole number.", true);
            return;
        }

        saveSettingsButton.setDisable(true);

        runner.run(
                () -> {
                    userService.saveMaxMissedCalls(value);
                    return true;
                },
                saved -> {
                    saveSettingsButton.setDisable(false);
                    show(settingsMessageLabel, "Settings saved.", false);
                },
                error -> {
                    saveSettingsButton.setDisable(false);
                    show(settingsMessageLabel, ErrorMessages.of(error), true);
                });
    }

    // =====================================================================
    // Small helpers
    // =====================================================================

    private static StringConverter<Role> roleConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(Role role) {
                return role == null ? "" : Labels.of(role);
            }

            @Override
            public Role fromString(String text) {
                return null;   // these boxes are never typed into
            }
        };
    }

    private static void show(Label label, String message, boolean isError) {
        label.setText(message);
        label.getStyleClass().removeAll("error-label", "success-label");
        label.getStyleClass().add(isError ? "error-label" : "success-label");
        label.setVisible(true);
        label.setManaged(true);
    }

    private static void hide(Label label) {
        label.setText("");
        label.setVisible(false);
        label.setManaged(false);
    }
}
