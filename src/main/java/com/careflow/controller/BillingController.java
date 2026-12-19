package com.careflow.controller;

import com.careflow.exception.HospitalException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Invoice;
import com.careflow.model.InvoiceItem;
import com.careflow.model.InvoiceSummaryView;
import com.careflow.model.Patient;
import com.careflow.model.Payment;
import com.careflow.model.ServiceItem;
import com.careflow.model.enums.EventType;
import com.careflow.model.enums.InvoiceStatus;
import com.careflow.model.enums.PaymentMethod;
import com.careflow.observer.DomainEventListener;
import com.careflow.observer.EventBus;
import com.careflow.service.BillingService;
import com.careflow.service.PatientService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.DateTimeUtil;
import com.careflow.util.Dialogs;
import com.careflow.util.Money;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Billing screen: browse/filter invoices, inspect items & payment history,
 * create invoices with optional services/discount, apply discounts, and record
 * partial or full payments protected by a per-dialog requestToken.
 */
public class BillingController implements DomainEventListener {

    @FXML private Parent rootPane;
    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilterCombo;

    @FXML private TableView<InvoiceSummaryView> invoiceTable;
    @FXML private TableColumn<InvoiceSummaryView, String> invNoCol;
    @FXML private TableColumn<InvoiceSummaryView, String> invPatientCol;
    @FXML private TableColumn<InvoiceSummaryView, String> invTotalCol;
    @FXML private TableColumn<InvoiceSummaryView, String> invPaidCol;
    @FXML private TableColumn<InvoiceSummaryView, String> invRemainingCol;
    @FXML private TableColumn<InvoiceSummaryView, String> invStatusCol;

    @FXML private Label detailTitleLabel;
    @FXML private Label subtotalLabel;
    @FXML private Label discountLabel;
    @FXML private Label totalLabel;
    @FXML private Label paidLabel;
    @FXML private Label remainingLabel;

    @FXML private TableView<InvoiceItem> itemTable;
    @FXML private TableColumn<InvoiceItem, String> lineTypeCol;
    @FXML private TableColumn<InvoiceItem, String> lineDescCol;
    @FXML private TableColumn<InvoiceItem, String> lineQtyCol;
    @FXML private TableColumn<InvoiceItem, String> lineUnitCol;
    @FXML private TableColumn<InvoiceItem, String> lineAmtCol;

    @FXML private TableView<Payment> paymentTable;
    @FXML private TableColumn<Payment, String> payDateCol;
    @FXML private TableColumn<Payment, String> payMethodCol;
    @FXML private TableColumn<Payment, String> payAmtCol;

    private final BillingService billingService;
    private final PatientService patientService;
    private final EventBus events;
    private final BackgroundRunner runner;

    private List<InvoiceSummaryView> allSummaries = List.of();
    private Invoice currentInvoice;

    public BillingController(BillingService billingService,
                             PatientService patientService,
                             EventBus events,
                             BackgroundRunner runner) {
        this.billingService = billingService;
        this.patientService = patientService;
        this.events = events;
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        invNoCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().invoiceNumber()));
        invPatientCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().patientName()));
        invTotalCol.setCellValueFactory(c -> new SimpleStringProperty(Money.format(c.getValue().total())));
        invPaidCol.setCellValueFactory(c -> new SimpleStringProperty(Money.format(c.getValue().paid())));
        invRemainingCol.setCellValueFactory(c -> new SimpleStringProperty(Money.format(c.getValue().remaining())));
        invStatusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().status().name()));

        lineTypeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getType().name()));
        lineDescCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDescription()));
        lineQtyCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getQuantity())));
        lineUnitCol.setCellValueFactory(c -> new SimpleStringProperty(Money.format(c.getValue().getUnitPrice())));
        lineAmtCol.setCellValueFactory(c -> new SimpleStringProperty(Money.format(c.getValue().getAmount())));

        payDateCol.setCellValueFactory(c -> new SimpleStringProperty(
                DateTimeUtil.formatDisplay(c.getValue().getPaidAt())));
        payMethodCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getMethod().name()));
        payAmtCol.setCellValueFactory(c -> new SimpleStringProperty(Money.format(c.getValue().getAmount())));

        statusFilterCombo.setItems(FXCollections.observableArrayList(
                "ALL", InvoiceStatus.UNPAID.name(), InvoiceStatus.PARTIALLY_PAID.name(), InvoiceStatus.PAID.name()));
        statusFilterCombo.setValue("ALL");

        invoiceTable.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldVal, newVal) -> loadDetails(newVal));

        events.subscribe(EventType.INVOICE, this);
        rootPane.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                events.unsubscribeAll(this);
            }
        });

        refresh();
    }

    @FXML
    public void refresh() {
        InvoiceSummaryView prev = invoiceTable.getSelectionModel().getSelectedItem();
        runner.run(
                billingService::allInvoices,
                list -> {
                    this.allSummaries = list;
                    applyFilter();
                    if (prev != null) {
                        invoiceTable.getItems().stream()
                                .filter(i -> i.invoiceId() == prev.invoiceId())
                                .findFirst()
                                .ifPresent(i -> invoiceTable.getSelectionModel().select(i));
                    }
                },
                this::showError);
    }

    @FXML
    private void applyFilter() {
        String filter = statusFilterCombo.getValue();
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        List<InvoiceSummaryView> filtered = allSummaries.stream()
                .filter(i -> "ALL".equals(filter) || i.status().name().equals(filter))
                .filter(i -> query.isEmpty()
                        || i.invoiceNumber().toLowerCase().contains(query)
                        || i.patientName().toLowerCase().contains(query))
                .collect(Collectors.toList());
        invoiceTable.setItems(FXCollections.observableArrayList(filtered));
    }

    private void loadDetails(InvoiceSummaryView summary) {
        if (summary == null) {
            currentInvoice = null;
            detailTitleLabel.setText("Select an invoice");
            subtotalLabel.setText("-");
            discountLabel.setText("-");
            totalLabel.setText("-");
            paidLabel.setText("-");
            remainingLabel.setText("-");
            itemTable.getItems().clear();
            paymentTable.getItems().clear();
            return;
        }
        runner.run(
                () -> billingService.details(summary.invoiceId()),
                inv -> {
                    currentInvoice = inv;
                    detailTitleLabel.setText(inv.getNumber() + " · " + summary.patientName()
                            + " (" + inv.getStatus() + ")");
                    subtotalLabel.setText(Money.format(inv.getSubtotal()));
                    discountLabel.setText(Money.format(inv.getDiscount()));
                    totalLabel.setText(Money.format(inv.getTotal()));
                    paidLabel.setText(Money.format(inv.getPaid()));
                    remainingLabel.setText(Money.format(inv.getRemaining()));
                    itemTable.setItems(FXCollections.observableArrayList(inv.getItems()));
                    paymentTable.setItems(FXCollections.observableArrayList(inv.getPayments()));
                },
                this::showError);
    }

    @FXML
    private void handleRecordPayment() {
        if (currentInvoice == null) {
            Dialogs.error("Select Invoice", "Select an invoice to record a payment.");
            return;
        }
        if (currentInvoice.getRemaining() <= 0) {
            Dialogs.info("Already Paid", "This invoice has no remaining balance.");
            return;
        }

        // One unique idempotency token per dialog prevents double-click duplicates.
        String requestToken = UUID.randomUUID().toString();

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Record Payment");
        dialog.setHeaderText(currentInvoice.getNumber()
                + " — Remaining: " + Money.format(currentInvoice.getRemaining()));
        ButtonType submitType = new ButtonType("Confirm Payment", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(submitType, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        TextField amountField = new TextField(Money.plain(currentInvoice.getRemaining()));
        ComboBox<PaymentMethod> methodCombo = new ComboBox<>(
                FXCollections.observableArrayList(PaymentMethod.values()));
        methodCombo.setValue(PaymentMethod.CASH);

        grid.add(new Label("Amount (EGP):"), 0, 0);
        grid.add(amountField, 1, 0);
        grid.add(new Label("Method:"), 0, 1);
        grid.add(methodCombo, 1, 1);
        dialog.getDialogPane().setContent(grid);

        Optional<ButtonType> chosen = dialog.showAndWait();
        if (chosen.isEmpty() || chosen.get() != submitType) {
            return;
        }

        long amount;
        try {
            amount = Money.parse(amountField.getText());
        } catch (ValidationException | IllegalArgumentException e) {
            Dialogs.error("Invalid Amount", e.getMessage());
            return;
        }
        PaymentMethod method = methodCombo.getValue();
        int invoiceId = currentInvoice.getId();

        runner.run(
                () -> billingService.recordPayment(invoiceId, amount, method, requestToken),
                payment -> {
                    Dialogs.info("Payment Recorded",
                            "Received " + Money.format(payment.getAmount()) + " via " + method + ".");
                    refresh();
                },
                this::showError);
    }

    @FXML
    private void handleApplyDiscount() {
        if (currentInvoice == null) {
            Dialogs.error("Select Invoice", "Select an invoice first.");
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Apply Discount");
        dialog.setHeaderText(currentInvoice.getNumber()
                + " — Subtotal: " + Money.format(currentInvoice.getSubtotal()));
        ButtonType ok = new ButtonType("Apply", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);

        TextField discountField = new TextField(Money.plain(currentInvoice.getDiscount()));
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        grid.add(new Label("Discount (EGP):"), 0, 0);
        grid.add(discountField, 1, 0);
        dialog.getDialogPane().setContent(grid);

        Optional<ButtonType> res = dialog.showAndWait();
        if (res.isEmpty() || res.get() != ok) {
            return;
        }
        long discount;
        try {
            discount = Money.parse(discountField.getText());
        } catch (ValidationException | IllegalArgumentException e) {
            Dialogs.error("Invalid Discount", e.getMessage());
            return;
        }
        int invoiceId = currentInvoice.getId();
        runner.run(
                () -> {
                    billingService.applyDiscount(invoiceId, discount);
                    return null;
                },
                ignored -> {
                    Dialogs.info("Discount Applied", "Invoice total updated.");
                    refresh();
                },
                this::showError);
    }

    @FXML
    private void handleCreateInvoice() {
        runner.run(
                () -> {
                    List<Patient> patients = patientService.getAllPatients();
                    List<ServiceItem> services = billingService.serviceItems();
                    return new Object[]{patients, services};
                },
                result -> {
                    @SuppressWarnings("unchecked")
                    List<Patient> patients = (List<Patient>) result[0];
                    @SuppressWarnings("unchecked")
                    List<ServiceItem> services = (List<ServiceItem>) result[1];
                    showCreateInvoiceDialog(patients, services);
                },
                this::showError);
    }

    private void showCreateInvoiceDialog(List<Patient> patients, List<ServiceItem> services) {
        if (patients.isEmpty()) {
            Dialogs.error("No Patients", "Register a patient before creating an invoice.");
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Create Invoice");
        dialog.setHeaderText("Create a standalone invoice using InvoiceBuilder");
        ButtonType create = new ButtonType("Create Invoice", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(create, ButtonType.CANCEL);

        ComboBox<Patient> patientCombo = new ComboBox<>(FXCollections.observableArrayList(patients));
        patientCombo.getSelectionModel().selectFirst();
        patientCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(Patient p) {
                return p == null ? "" : p.getFullName() + " (" + p.getPhone() + ")";
            }
            @Override
            public Patient fromString(String s) {
                return null;
            }
        });

        TextField consultFeeField = new TextField("0.00");
        TextField discountField = new TextField("0.00");
        VBox serviceBoxes = new VBox(6);
        List<CheckBox> checks = new ArrayList<>();
        for (ServiceItem item : services) {
            CheckBox cb = new CheckBox(item.toString());
            cb.setUserData(item);
            checks.add(cb);
            serviceBoxes.getChildren().add(cb);
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        grid.add(new Label("Patient:"), 0, 0);
        grid.add(patientCombo, 1, 0);
        grid.add(new Label("Consultation Fee (EGP):"), 0, 1);
        grid.add(consultFeeField, 1, 1);
        grid.add(new Label("Services:"), 0, 2);
        grid.add(serviceBoxes, 1, 2);
        grid.add(new Label("Discount (EGP):"), 0, 3);
        grid.add(discountField, 1, 3);
        dialog.getDialogPane().setContent(grid);

        Optional<ButtonType> res = dialog.showAndWait();
        if (res.isEmpty() || res.get() != create) {
            return;
        }
        try {
            Patient selectedPatient = patientCombo.getValue();
            long fee = Money.parse(consultFeeField.getText());
            long discount = Money.parse(discountField.getText());
            List<ServiceItem> chosenServices = new ArrayList<>();
            for (CheckBox cb : checks) {
                if (cb.isSelected()) {
                    chosenServices.add((ServiceItem) cb.getUserData());
                }
            }
            runner.run(
                    () -> billingService.createInvoice(
                            selectedPatient.getId(), null, chosenServices, fee, discount),
                    inv -> {
                        Dialogs.info("Invoice Created", "Created " + inv.getNumber() + ".");
                        refresh();
                    },
                    this::showError);
        } catch (ValidationException | IllegalArgumentException e) {
            Dialogs.error("Invalid Invoice", e.getMessage());
        }
    }

    @Override
    public void onEvent(EventType type) {
        Platform.runLater(this::refresh);
    }

    private void showError(Throwable error) {
        if (error instanceof HospitalException) {
            Dialogs.error("Billing Error", error.getMessage());
        } else {
            error.printStackTrace();
            Dialogs.error("Unexpected Error", "Could not complete the operation. Please try again.");
        }
    }
}
