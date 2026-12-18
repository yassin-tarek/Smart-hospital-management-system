package com.careflow.app;

import com.careflow.controller.LoginController;
import com.careflow.controller.MainController;
import com.careflow.controller.PlaceholderController;
import com.careflow.dao.PermissionDao;
import com.careflow.dao.UserDao;
import com.careflow.service.AccessControl;
import com.careflow.service.AuthService;
import com.careflow.service.Session;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.Navigator;
import javafx.stage.Stage;

/**
 * Creates every shared object once and hands each class what it needs.
 * This is the only place that says "new UserDao()", so replacing a part
 * (for example in a test) means changing one line here.
 */
public class AppContext {

    private final UserDao userDao;
    private final PermissionDao permissionDao;

    private final Session session;
    private final AccessControl accessControl;
    private final AuthService authService;

    private final BackgroundRunner backgroundRunner;
    private final Navigator navigator;

    public AppContext(Stage stage) {
        this.userDao = new UserDao();
        this.permissionDao = new PermissionDao();

        this.session = new Session();
        this.accessControl = new AccessControl(session);
        this.authService = new AuthService(userDao, permissionDao, session);

        this.backgroundRunner = new BackgroundRunner();
        this.navigator = new Navigator(stage, this);
    }

    /**
     * Called by FXMLLoader every time an FXML file names a controller.
     * It builds the controller and passes in the objects it needs.
     */
    public Object createController(Class<?> type) {

        if (type == LoginController.class) {
            return new LoginController(
                    authService, navigator, backgroundRunner);
        }
        if (type == MainController.class) {
            return new MainController(
                    session, accessControl, authService, navigator);
        }
        if (type == PlaceholderController.class) {
            return new PlaceholderController();
        }

        throw new IllegalArgumentException(
                "Unknown controller: " + type.getName());
    }

    public AccessControl getAccessControl() {
        return accessControl;
    }

    public Navigator getNavigator() {
        return navigator;
    }

    /** Stops background threads when the application closes. */
    public void shutdown() {
        backgroundRunner.shutdown();
    }
}
