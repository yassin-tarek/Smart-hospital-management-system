package com.careflow.controller;

import com.careflow.exception.HospitalException;
import com.careflow.model.User;
import com.careflow.model.enums.Role;
import com.careflow.service.AccessControl;
import com.careflow.service.AuthService;
import com.careflow.service.Session;
import com.careflow.util.Dialogs;
import com.careflow.util.Navigator;
import com.careflow.util.Screen;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * The main window: a sidebar that shows only the screens the current
 * user is allowed to open, and an area where the chosen screen appears.
 */
public class MainController {

    @FXML private VBox menuBox;
    @FXML private StackPane contentPane;
    @FXML private Label pageTitleLabel;
    @FXML private Label userNameLabel;
    @FXML private Label userRoleLabel;

    private final Session session;
    private final AccessControl accessControl;
    private final AuthService authService;
    private final Navigator navigator;

    // Only one menu button can be selected at a time.
    private final ToggleGroup menuGroup = new ToggleGroup();

    public MainController(
            Session session,
            AccessControl accessControl,
            AuthService authService,
            Navigator navigator) {

        this.session = session;
        this.accessControl = accessControl;
        this.authService = authService;
        this.navigator = navigator;
    }

    @FXML
    private void initialize() {

        navigator.setContentArea(contentPane);

        User user = session.getCurrentUser();
        userNameLabel.setText(user.getFullName());
        userRoleLabel.setText(roleName(user.getRole()));

        ToggleButton first = null;

        for (Screen screen : Screen.values()) {
            if (accessControl.canAny(screen.getAnyOf())) {
                ToggleButton button = createMenuButton(screen);
                menuBox.getChildren().add(button);
                if (first == null) {
                    first = button;
                }
            }
        }

        if (first != null) {
            first.fire();   // open the first allowed screen
        }
    }

    @FXML
    private void handleLogout() {
        if (Dialogs.confirm("Log out", "Do you want to log out?")) {
            authService.logout();
            navigator.showLogin();
        }
    }

    private ToggleButton createMenuButton(Screen screen) {

        ToggleButton button = new ToggleButton(screen.getTitle());
        button.setToggleGroup(menuGroup);
        button.setMaxWidth(Double.MAX_VALUE);
        button.getStyleClass().add("menu-button");
        button.setAccessibleText("Open " + screen.getTitle());

        button.setOnAction(event -> {
            button.setSelected(true);   // clicking again must not unselect
            open(screen);
        });

        return button;
    }

    private void open(Screen screen) {
        try {
            pageTitleLabel.setText(screen.getTitle());
            navigator.goTo(screen);
        } catch (HospitalException e) {
            Dialogs.error("Cannot open " + screen.getTitle(), e.getMessage());
        }
    }

    private static String roleName(Role role) {
        if (role == Role.ADMIN) {
            return "Administrator";
        }
        String name = role.name();
        return name.charAt(0) + name.substring(1).toLowerCase();
    }
}
