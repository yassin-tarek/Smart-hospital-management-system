package com.careflow.controller;

import com.careflow.exception.HospitalException;
import com.careflow.model.DailyCount;
import com.careflow.model.DailyRevenue;
import com.careflow.model.DepartmentBreakdown;
import com.careflow.service.ReportService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.Dialogs;
import com.careflow.util.Money;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.time.LocalDate;
import java.util.List;

/**
 * Financial & operational reports screen (requires REPORT_VIEW).
 * Charts daily revenue, daily appointments, and per-department breakdown.
 */
public class ReportController {

    @FXML private DatePicker fromPicker;
    @FXML private DatePicker toPicker;

    @FXML private Label totalRevenueLabel;
    @FXML private Label outstandingLabel;
    @FXML private Label totalAppointmentsLabel;

    @FXML private LineChart<String, Number> revenueChart;
    @FXML private BarChart<String, Number> appointmentsChart;

    @FXML private TableView<DepartmentBreakdown> departmentTable;
    @FXML private TableColumn<DepartmentBreakdown, String> deptNameCol;
    @FXML private TableColumn<DepartmentBreakdown, String> deptApptCol;
    @FXML private TableColumn<DepartmentBreakdown, String> deptRevenueCol;

    private final ReportService reportService;
    private final BackgroundRunner runner;

    private record ReportBundle(long totalRevenue,
                                long outstanding,
                                List<DailyRevenue> revenueSeries,
                                List<DailyCount> apptSeries,
                                List<DepartmentBreakdown> departments) { }

    public ReportController(ReportService reportService, BackgroundRunner runner) {
        this.reportService = reportService;
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        deptNameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().departmentName()));
        deptApptCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().appointments())));
        deptRevenueCol.setCellValueFactory(c -> new SimpleStringProperty(Money.format(c.getValue().revenue())));

        LocalDate today = LocalDate.now();
        fromPicker.setValue(today.minusDays(29));
        toPicker.setValue(today);

        generate();
    }

    @FXML
    public void generate() {
        LocalDate from = fromPicker.getValue();
        LocalDate to = toPicker.getValue();
        runner.run(
                () -> new ReportBundle(
                        reportService.totalRevenue(from, to),
                        reportService.outstandingTotal(),
                        reportService.revenue(from, to),
                        reportService.appointmentsPerDay(from, to),
                        reportService.departmentBreakdown(from, to)),
                this::render,
                this::showError);
    }

    @FXML
    private void applyLast7Days() {
        LocalDate today = LocalDate.now();
        fromPicker.setValue(today.minusDays(6));
        toPicker.setValue(today);
        generate();
    }

    @FXML
    private void applyLast30Days() {
        LocalDate today = LocalDate.now();
        fromPicker.setValue(today.minusDays(29));
        toPicker.setValue(today);
        generate();
    }

    @FXML
    private void applyThisYear() {
        LocalDate today = LocalDate.now();
        fromPicker.setValue(LocalDate.of(today.getYear(), 1, 1));
        toPicker.setValue(LocalDate.of(today.getYear(), 12, 31));
        generate();
    }

    private void render(ReportBundle bundle) {
        totalRevenueLabel.setText(Money.format(bundle.totalRevenue()));
        outstandingLabel.setText(Money.format(bundle.outstanding()));
        int totalAppts = bundle.apptSeries().stream().mapToInt(DailyCount::count).sum();
        totalAppointmentsLabel.setText(String.valueOf(totalAppts));

        XYChart.Series<String, Number> revSeries = new XYChart.Series<>();
        revSeries.setName("Revenue (EGP)");
        for (DailyRevenue point : bundle.revenueSeries()) {
            revSeries.getData().add(new XYChart.Data<>(point.date(), point.amount() / 100.0));
        }
        revenueChart.getData().clear();
        revenueChart.getData().add(revSeries);

        XYChart.Series<String, Number> apptSeries = new XYChart.Series<>();
        apptSeries.setName("Appointments");
        for (DailyCount point : bundle.apptSeries()) {
            apptSeries.getData().add(new XYChart.Data<>(point.date(), point.count()));
        }
        appointmentsChart.getData().clear();
        appointmentsChart.getData().add(apptSeries);

        departmentTable.setItems(FXCollections.observableArrayList(bundle.departments()));
    }

    private void showError(Throwable error) {
        if (error instanceof HospitalException) {
            Dialogs.error("Report Error", error.getMessage());
        } else {
            error.printStackTrace();
            Dialogs.error("Unexpected Error", "Could not generate report. Please try again.");
        }
    }
}
