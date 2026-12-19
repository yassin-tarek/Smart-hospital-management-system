package com.careflow.app;

import com.careflow.controller.AppointmentController;
import com.careflow.controller.BillingController;
import com.careflow.controller.ConsultationController;
import com.careflow.controller.DashboardController;
import com.careflow.controller.DoctorController;
import com.careflow.controller.LoginController;
import com.careflow.controller.MainController;
import com.careflow.controller.PatientController;
import com.careflow.controller.PatientFormController;
import com.careflow.controller.PatientHistoryController;
import com.careflow.controller.PharmacyController;
import com.careflow.controller.PlaceholderController;
import com.careflow.controller.QueueController;
import com.careflow.controller.ReportController;
import com.careflow.controller.UserController;
import com.careflow.dao.ActivityLogDao;
import com.careflow.dao.ConsultationDao;
import com.careflow.dao.DoctorDao;
import com.careflow.dao.InvoiceDao;
import com.careflow.dao.MedicationDao;
import com.careflow.dao.PaymentDao;
import com.careflow.dao.PermissionDao;
import com.careflow.dao.PrescriptionDao;
import com.careflow.dao.ReportDao;
import com.careflow.dao.ServiceItemDao;
import com.careflow.dao.SettingDao;
import com.careflow.dao.UserDao;
import com.careflow.dao.jdbc.JdbcActivityLogDao;
import com.careflow.dao.jdbc.JdbcConsultationDao;
import com.careflow.dao.jdbc.JdbcInvoiceDao;
import com.careflow.dao.jdbc.JdbcMedicationDao;
import com.careflow.dao.jdbc.JdbcPaymentDao;
import com.careflow.dao.jdbc.JdbcPrescriptionDao;
import com.careflow.dao.jdbc.JdbcReportDao;
import com.careflow.dao.jdbc.JdbcServiceItemDao;
import com.careflow.database.TransactionManager;
import com.careflow.observer.EventBus;
import com.careflow.service.AccessControl;
import com.careflow.service.AppointmentService;
import com.careflow.service.AuthService;
import com.careflow.service.BillingService;
import com.careflow.service.ConsultationFacade;
import com.careflow.service.ConsultationService;
import com.careflow.service.DepartmentService;
import com.careflow.service.DoctorService;
import com.careflow.service.PatientService;
import com.careflow.service.PharmacyService;
import com.careflow.service.QueueService;
import com.careflow.service.ReportService;
import com.careflow.service.Session;
import com.careflow.service.UserService;
import com.careflow.service.impl.AppointmentServiceImpl;
import com.careflow.service.impl.BillingServiceImpl;
import com.careflow.service.impl.PharmacyServiceImpl;
import com.careflow.service.impl.QueueServiceImpl;
import com.careflow.service.proxy.AppointmentServiceProxy;
import com.careflow.service.proxy.BillingServiceProxy;
import com.careflow.service.proxy.PharmacyServiceProxy;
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
    private final EventBus events;

    // Stage 6-8 DAOs
    private final ConsultationDao consultationDao;
    private final PrescriptionDao prescriptionDao;
    private final MedicationDao medicationDao;
    private final InvoiceDao invoiceDao;
    private final PaymentDao paymentDao;
    private final ServiceItemDao serviceItemDao;
    private final ActivityLogDao activityLogDao;
    private final ReportDao reportDao;

    private final PatientService patientService;
    private final DoctorService doctorService;
    private final DepartmentService departmentService;
    private final UserService userService;
    private final AppointmentService appointmentService;
    private final QueueService queueService;
    private final ConsultationService consultationService;
    private final ConsultationFacade consultationFacade;
    private final PharmacyService pharmacyService;
    private final BillingService billingService;
    private final ReportService reportService;

    private final BackgroundRunner backgroundRunner;
    private final Navigator navigator;

    public AppContext(Stage stage) {
        this.userDao = new UserDao();
        this.permissionDao = new PermissionDao();

        this.session = new Session();
        this.accessControl = new AccessControl(session);
        this.authService = new AuthService(userDao, permissionDao, session);

        this.transactionManager = new TransactionManager();
        this.events = new EventBus();

        this.consultationDao = new JdbcConsultationDao();
        this.prescriptionDao = new JdbcPrescriptionDao();
        this.medicationDao = new JdbcMedicationDao();
        this.invoiceDao = new JdbcInvoiceDao();
        this.paymentDao = new JdbcPaymentDao();
        this.serviceItemDao = new JdbcServiceItemDao();
        this.activityLogDao = new JdbcActivityLogDao();
        this.reportDao = new JdbcReportDao();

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

        // Stage 6: Consultation & atomic facade
        this.consultationService = new ConsultationService(
                transactionManager, consultationDao, prescriptionDao, medicationDao, events, accessControl);
        this.consultationFacade = new ConsultationFacade(
                transactionManager, consultationDao, prescriptionDao, invoiceDao, activityLogDao,
                events, accessControl, session);

        // Stage 7: Pharmacy & Billing behind authorization proxies
        PharmacyService realPharmacy = new PharmacyServiceImpl(
                transactionManager, prescriptionDao, medicationDao, invoiceDao, consultationDao,
                activityLogDao, events, session);
        this.pharmacyService = new PharmacyServiceProxy(realPharmacy, accessControl);

        BillingService realBilling = new BillingServiceImpl(
                transactionManager, invoiceDao, paymentDao, serviceItemDao, activityLogDao,
                events, session);
        this.billingService = new BillingServiceProxy(realBilling, accessControl);

        // Stage 8: Reports & Dashboard
        this.reportService = new ReportService(
                transactionManager, reportDao, activityLogDao, accessControl);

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
        if (type == DashboardController.class) {
            return new DashboardController(reportService, events, backgroundRunner);
        }
        if (type == ConsultationController.class) {
            return new ConsultationController(
                    consultationService, consultationFacade, session, backgroundRunner);
        }
        if (type == PharmacyController.class) {
            return new PharmacyController(pharmacyService, events, backgroundRunner);
        }
        if (type == BillingController.class) {
            return new BillingController(billingService, patientService, events, backgroundRunner);
        }
        if (type == ReportController.class) {
            return new ReportController(reportService, backgroundRunner);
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

    public EventBus getEvents() {
        return events;
    }

    public void shutdown() {
        backgroundRunner.shutdown();
    }
}