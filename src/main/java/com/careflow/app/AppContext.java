
package com.careflow.app;

import com.careflow.controller.LoginController;
import com.careflow.controller.MainController;
import com.careflow.controller.PlaceholderController;
import com.careflow.controller.QueueController;

import com.careflow.dao.PermissionDao;
import com.careflow.dao.UserDao;

import com.careflow.database.TransactionManager;

import com.careflow.service.AccessControl;
import com.careflow.service.AuthService;
import com.careflow.service.QueueService;
import com.careflow.service.Session;

import com.careflow.service.impl.QueueServiceImpl;

import com.careflow.util.BackgroundRunner;
import com.careflow.util.Navigator;

import javafx.stage.Stage;

public class AppContext {

    private final UserDao userDao;
    private final PermissionDao permissionDao;

    private final Session session;
    private final AccessControl accessControl;
    private final AuthService authService;

    private final TransactionManager transactionManager;
    private final QueueService queueService;

    private final BackgroundRunner backgroundRunner;
    private final Navigator navigator;

    public AppContext(Stage stage) {

        this.userDao = new UserDao();
        this.permissionDao = new PermissionDao();

        this.session = new Session();
        this.accessControl = new AccessControl(session);
        this.authService = new AuthService(
                userDao, permissionDao, session);

        this.transactionManager = new TransactionManager();
        this.queueService = new QueueServiceImpl(transactionManager);

        this.backgroundRunner = new BackgroundRunner();
        this.navigator = new Navigator(stage, this);
    }

    public Object createController(Class<?> type) {

        if (type == LoginController.class) {
            return new LoginController(
                    authService, navigator, backgroundRunner);
        }

        if (type == MainController.class) {
            return new MainController(
                    session, accessControl, authService, navigator);
        }

        if (type == QueueController.class) {
            return new QueueController(
                    queueService, session, accessControl);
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

    public QueueService getQueueService() {
        return queueService;
    }

    public TransactionManager getTransactionManager() {
        return transactionManager;
    }

    public void shutdown() {
        backgroundRunner.shutdown();
    }
}
