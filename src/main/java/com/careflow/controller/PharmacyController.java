package com.careflow.controller;

import com.careflow.exception.HospitalException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Medication;
import com.careflow.model.PendingPrescriptionView;
import com.careflow.model.PrescriptionItemView;
import com.careflow.model.enums.EventType;
import com.careflow.observer.DomainEventListener;
import com.careflow.observer.EventBus;
import com.careflow.service.PharmacyService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.Dialogs;
import com.careflow.util.Money;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;

import java.util.List;
import java.util.Optional;

/**
 * Pharmacy screen: pending prescriptions (full or partial dispensing, rejection)
 * and medication inventory (search, low-stock alerts, add medication, restock).
 */
public class PharmacyController implements DomainEventListener {

    @FXML private Parent rootPane;

    // Pending prescriptions tab
    @FXML private TableView<PendingPrescriptionView> pendingTable;
    @FXML private TableColumn<PendingPrescriptionView, String> rxIdCol;
    @FXML private TableColumn<PendingPrescriptionView, String> rxPatientCol;
    @FXML private TableColumn<PendingPrescriptionView, String> rxDoctorCol;
    @FXML private TableColumn<PendingPrescriptionView, String> rxStatusCol;
    @FXML private TableColumn<PendingPrescriptionView, String> rxDateCol;

    @FXML private TableView<PrescriptionItemView> itemsTable;
    @FXML private TableColumn<PrescriptionItemView, String> itemMedCol;
    @FXML private TableColumn<PrescriptionItemView, String> itemDosageCol;
    @FXML private TableColumn<PrescriptionItemView, String> itemPrescribedCol;
    @FXML private TableColumn<PrescriptionItemView, String> itemDispensedCol;
    @FXML private TableColumn<PrescriptionItemView, String> itemRemainingCol;
    @FXML private TableColumn<PrescriptionItemView, String> itemStockCol;
    @FXML private TableColumn<PrescriptionItemView, String> itemPriceCol;

    @FXML private TextField dispenseQtyField;

    // Inventory tab
    @FXML private TextField searchField;
    @FXML private Label lowStockCountLabel;
    @FXML private TableView<Medication> inventoryTable;
    @FXML private TableColumn<Medication, String> medNameCol;
    @FXML private TableColumn<Medication, String> medCategoryCol;
    @FXML private TableColumn<Medication, String> medStockCol;
    @FXML private TableColumn<Medication, String> medReorderCol;
    @FXML private TableColumn<Medication, String> medPriceCol;
    @FXML private TableColumn<Medication, String> medStatusCol;

    @FXML private TextField newMedNameField;
    @FXML private TextField newMedCategoryField;
    @FXML private TextField newMedStockField;
    @FXML private TextField newMedReorderField;
    @FXML private TextField newMedPriceField;

    private final PharmacyService pharmacyService;
    private final EventBus events;
    private final BackgroundRunner runner;

    private record PharmacySnapshot(List<PendingPrescriptionView> pending,
                                    List<Medication> medications,
                                    int lowStockCount) { }

    public PharmacyController(PharmacyService pharmacyService,
                              EventBus events,
                              BackgroundRunner runner) {
        this.pharmacyService = pharmacyService;
        this.events = events;
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        rxIdCol.setCellValueFactory(c -> new SimpleStringProperty("#" + c.getValue().prescriptionId()));
        rxPatientCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().patientName()));
        rxDoctorCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().doctorName()));
        rxStatusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().status().name()));
        rxDateCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().createdAt()));

        itemMedCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().medicationName()));
        itemDosageCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().dosage() + " · " + c.getValue().frequency()));
        itemPrescribedCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().prescribedQty())));
        itemDispensedCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().dispensedQty())));
        itemRemainingCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().remainingToDispense())));
        itemStockCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().stockQty())));
        itemPriceCol.setCellValueFactory(c -> new SimpleStringProperty(Money.format(c.getValue().unitPrice())));

        medNameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getName()));
        medCategoryCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCategory()));
        medStockCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getStockQty())));
        medReorderCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getReorderLevel())));
        medPriceCol.setCellValueFactory(c -> new SimpleStringProperty(Money.format(c.getValue().getUnitPrice())));
        medStatusCol.setCellValueFactory(c -> {
            Medication m = c.getValue();
            if (m.isOutOfStock()) return new SimpleStringProperty("OUT OF STOCK");
            if (m.isLowStock()) return new SimpleStringProperty("LOW STOCK");
            return new SimpleStringProperty("OK");
        });

        pendingTable.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldVal, newVal) -> loadItemsFor(newVal));
        itemsTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                dispenseQtyField.setText(String.valueOf(newVal.remainingToDispense()));
            }
        });

        events.subscribe(EventType.STOCK, this);
        rootPane.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                events.unsubscribeAll(this);
            }
        });

        refresh();
    }

    @FXML
    public void refresh() {
        String keyword = searchField.getText();
        runner.run(
                () -> new PharmacySnapshot(
                        pharmacyService.pending(),
                        pharmacyService.searchMedications(keyword),
                        pharmacyService.lowStock().size()),
                snap -> {
                    PendingPrescriptionView prev = pendingTable.getSelectionModel().getSelectedItem();
                    pendingTable.setItems(FXCollections.observableArrayList(snap.pending()));
                    inventoryTable.setItems(FXCollections.observableArrayList(snap.medications()));
                    lowStockCountLabel.setText("Low stock items: " + snap.lowStockCount());
                    if (prev != null) {
                        snap.pending().stream()
                                .filter(p -> p.prescriptionId() == prev.prescriptionId())
                                .findFirst()
                                .ifPresent(p -> pendingTable.getSelectionModel().select(p));
                    }
                    if (pendingTable.getSelectionModel().getSelectedItem() == null) {
                        itemsTable.getItems().clear();
                    }
                },
                this::showError);
    }

    private void loadItemsFor(PendingPrescriptionView rx) {
        if (rx == null) {
            itemsTable.getItems().clear();
            return;
        }
        runner.run(
                () -> pharmacyService.itemsOf(rx.prescriptionId()),
                items -> itemsTable.setItems(FXCollections.observableArrayList(items)),
                this::showError);
    }

    @FXML
    private void handleDispense() {
        PrescriptionItemView selected = itemsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select Item", "Select a medication line to dispense.");
            return;
        }
        int qty;
        try {
            qty = Integer.parseInt(dispenseQtyField.getText().trim());
        } catch (RuntimeException e) {
            Dialogs.error("Invalid Quantity", "Enter a valid whole number.");
            return;
        }
        runner.run(
                () -> pharmacyService.dispense(selected.itemId(), qty),
                record -> {
                    Dialogs.info("Dispensed",
                            "Dispensed " + qty + " x " + selected.medicationName()
                                    + " and added charge to the patient's invoice.");
                    refresh();
                },
                this::showError);
    }

    @FXML
    private void handleReject() {
        PendingPrescriptionView selected = pendingTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select Prescription", "Select a prescription to reject.");
            return;
        }
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Reject Prescription");
        dialog.setHeaderText("Reject Rx #" + selected.prescriptionId() + " (" + selected.patientName() + ")");
        dialog.setContentText("Reason:");
        Optional<String> reason = dialog.showAndWait();
        if (reason.isEmpty() || reason.get().isBlank()) {
            return;
        }
        runner.run(
                () -> {
                    pharmacyService.reject(selected.prescriptionId(), reason.get());
                    return null;
                },
                ignored -> {
                    Dialogs.info("Rejected", "Prescription #" + selected.prescriptionId() + " rejected.");
                    refresh();
                },
                this::showError);
    }

    @FXML
    private void handleSearch() {
        refresh();
    }

    @FXML
    private void handleAddStock() {
        Medication selected = inventoryTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select Medication", "Select a medication from the inventory table.");
            return;
        }
        TextInputDialog dialog = new TextInputDialog("10");
        dialog.setTitle("Add Stock");
        dialog.setHeaderText("Restock " + selected.getName() + " (current: " + selected.getStockQty() + ")");
        dialog.setContentText("Quantity to add:");
        Optional<String> entered = dialog.showAndWait();
        if (entered.isEmpty()) {
            return;
        }
        int qty;
        try {
            qty = Integer.parseInt(entered.get().trim());
        } catch (RuntimeException e) {
            Dialogs.error("Invalid Quantity", "Enter a positive whole number.");
            return;
        }
        runner.run(
                () -> {
                    pharmacyService.addStock(selected.getId(), qty);
                    return null;
                },
                ignored -> {
                    Dialogs.info("Stock Updated", "Added " + qty + " units to " + selected.getName() + ".");
                    refresh();
                },
                this::showError);
    }

    @FXML
    private void handleAddMedication() {
        try {
            String name = newMedNameField.getText();
            String category = newMedCategoryField.getText();
            int stock = Integer.parseInt(newMedStockField.getText().trim());
            int reorder = Integer.parseInt(newMedReorderField.getText().trim());
            long unitPrice = Money.parse(newMedPriceField.getText());
            Medication med = new Medication(0, name, category, stock, reorder, unitPrice, true);

            runner.run(
                    () -> pharmacyService.addMedication(med),
                    saved -> {
                        newMedNameField.clear();
                        newMedCategoryField.clear();
                        newMedStockField.clear();
                        newMedReorderField.clear();
                        newMedPriceField.clear();
                        Dialogs.info("Medication Added", saved.getName() + " added to inventory.");
                        refresh();
                    },
                    this::showError);
        } catch (ValidationException | IllegalArgumentException e) {
            Dialogs.error("Invalid Medication", e.getMessage());
        } catch (RuntimeException e) {
            Dialogs.error("Invalid Input", "Stock and reorder level must be whole numbers.");
        }
    }

    @Override
    public void onEvent(EventType type) {
        Platform.runLater(this::refresh);
    }

    private void showError(Throwable error) {
        if (error instanceof HospitalException) {
            Dialogs.error("Pharmacy Error", error.getMessage());
        } else {
            error.printStackTrace();
            Dialogs.error("Unexpected Error", "Could not complete the operation. Please try again.");
        }
    }
}
