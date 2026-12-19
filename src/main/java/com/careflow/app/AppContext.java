package com.careflow.app;

import com.careflow.controller.AppointmentController;
import com.careflow.controller.DoctorController;
import com.careflow.controller.LoginController;
import com.careflow.controller.MainController;
import com.careflow.controller.PatientController;
import com.careflow.controller.PatientFormController;
import com.careflow.controller.PatientHistoryController;
import com.careflow.controller.PlaceholderController;
import com.careflow.controller.QueueController;
import com.careflow.controller.UserController;
import com.careflow.dao.DoctorDao;
import com.careflow.dao.PermissionDao;
import com.careflow.dao.SettingDao;
import com.careflow.dao.UserDao;
import com.careflow.database.TransactionManager;
import com.careflow.service.AccessControl;
import com.careflow.service.AppointmentService;
import com.careflow.service.AuthService;
import com.careflow.service.DepartmentService;
import com.careflow.service.DoctorService;
import com.careflow.service.PatientService;
import com.careflow.service.QueueService;
import com.careflow.service.Session;
import com.careflow.service.UserService;
import com.careflow.service.impl.AppointmentServiceImpl;
import com.careflow.service.impl.QueueServiceImpl;
import com.careflow.service.proxy.AppointmentServiceProxy;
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

    // One TransactionManager for the whole application: its lock is what
    // lines up simultaneous writes, so every service must share it.
    private final TransactionManager transactionManager;

    private final PatientService patientService;
    private final DoctorService doctorService;
    private final DepartmentService departmentService;
    private final UserService userService;
    private final AppointmentService appointmentService;
    private final QueueService queueService;

    private final BackgroundRunner backgroundRunner;
    private final Navigator navigator;

    public AppContext(Stage stage) {
        this.userDao = new UserDao();
        this.permissionDao = new PermissionDao();

        this.session = new Session();
        this.accessControl = new AccessControl(session);
        this.authService = new AuthService(userDao, permissionDao, session);

        this.transactionManager = new TransactionManager();

        this.patientService = new PatientService();
        this.doctorService = new DoctorService(transactionManager);
        this.departmentService = new DepartmentService();
        this.userService = new UserService(
                userDao, permissionDao, new SettingDao(), new DoctorDao(),
                session, accessControl);

        // The proxy checks permissions, then forwards to the real service.
        this.appointmentService = new AppointmentServiceProxy(
                new AppointmentServiceImpl(transactionManager, session),
                accessControl);
        this.queueService = new QueueServiceImpl(transactionManager);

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
        if (type == PatientController.class) {
            return new PatientController(
                    patientService, navigator, backgroundRunner);
        }
        if (type == PatientFormController.class) {
            return new PatientFormController(
                    patientService, backgroundRunner);
        }
        if (type == PatientHistoryController.class) {
            return new PatientHistoryController(
                    appointmentService, doctorService, backgroundRunner);
        }
        if (type == DoctorController.class) {
            return new DoctorController(
                    doctorService, departmentService, userService,
                    backgroundRunner);
        }
        if (type == UserController.class) {
            return new UserController(userService, backgroundRunner);
        }
        if (type == QueueController.class) {
            return new QueueController(
                    queueService, session, accessControl);
        }
        if (type == AppointmentController.class) {
            return new AppointmentController(
            appointmentService, doctorService, patientService,
            departmentService, backgroundRunner);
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