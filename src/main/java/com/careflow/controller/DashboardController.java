package com.careflow.controller;

import com.careflow.model.ActivityEntry;
import com.careflow.model.DailyCount;
import com.careflow.model.DashboardSummary;
import com.careflow.model.enums.EventType;
import com.careflow.observer.DomainEventListener;
import com.careflow.observer.EventBus;
import com.careflow.service.ReportService;
import com.careflow.util.BackgroundRunner;
import com.careflow.util.DateTimeUtil;
import com.careflow.util.Money;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.time.LocalDate;
import java.util.List;

/**
 * Live Overview dashboard showing KPI cards, recent 7-day appointment volume,
 * and recent audit activity. Refreshes automatically when EventBus fires.
 */
public class DashboardController implements DomainEventListener {

    @FXML private Parent rootPane;
    @FXML private Label patientsLabel;
    @FXML private Label appointmentsLabel;
    @FXML private Label waitingLabel;
    @FXML private Label completedLabel;
    @FXML private Label cancelledLabel;
    @FXML private Label revenueLabel;
    @FXML private Label lowStockLabel;
    @FXML private Label dateLabel;

    @FXML private BarChart<String, Number> appointmentsChart;

    @FXML private TableView<ActivityEntry> activityTable;
    @FXML private TableColumn<ActivityEntry, String> timeCol;
    @FXML private TableColumn<ActivityEntry, String> actionCol;
    @FXML private TableColumn<ActivityEntry, String> detailsCol;

    private final ReportService reportService;
    private final EventBus events;
    private final BackgroundRunner runner;

    private record DashboardData(DashboardSummary summary,
                                 List<DailyCount> chartPoints,
                                 List<ActivityEntry> activity) { }

    public DashboardController(ReportService reportService,
                               EventBus events,
                               BackgroundRunner runner) {
        this.reportService = reportService;
        this.events = events;
        this.runner = runner;
    }

    @FXML
    private void initialize() {
        timeCol.setCellValueFactory(c -> new SimpleStringProperty(
                DateTimeUtil.formatDisplay(c.getValue().getCreatedAt())));
        actionCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAction()));
        detailsCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getDetails() == null ? "" : c.getValue().getDetails()));

        for (EventType type : EventType.values()) {
            events.subscribe(type, this);
        }
        // Unsubscribe automatically when user navigates away to avoid leaks.
        rootPane.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                events.unsubscribeAll(this);
            }
        });

        refresh();
    }

    @FXML
    public void refresh() {
        LocalDate today = LocalDate.now();
        dateLabel.setText("Live snapshot · " + today);
        LocalDate from = today.minusDays(6);

        runner.run(
                () -> new DashboardData(
                        reportService.dashboard(today),
                        reportService.dashboardAppointmentsPerDay(from, today),
                        reportService.recentActivity(20)),
                this::applyData,
                error -> error.printStackTrace());
    }

    private void applyData(DashboardData data) {
        DashboardSummary s = data.summary();
        patientsLabel.setText(String.valueOf(s.getPatients()));
        appointmentsLabel.setText(String.valueOf(s.getAppointmentsToday()));
        waitingLabel.setText(String.valueOf(s.getWaiting()));
        completedLabel.setText(String.valueOf(s.getCompleted()));
        cancelledLabel.setText(String.valueOf(s.getCancelled()));
        revenueLabel.setText(Money.format(s.getRevenue()));
        lowStockLabel.setText(String.valueOf(s.getLowStock()));

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        series.setName("Appointments");
        for (DailyCount point : data.chartPoints()) {
            series.getData().add(new XYChart.Data<>(point.date(), point.count()));
        }
        appointmentsChart.getData().clear();
        appointmentsChart.getData().add(series);

        activityTable.setItems(FXCollections.observableArrayList(data.activity()));
    }

    @Override
    public void onEvent(EventType type) {
        Platform.runLater(this::refresh);
    }
}
