package com.careflow.model;

/** Carries live KPI numbers for the dashboard Overview screen. */
public class DashboardSummary {

    private int patients;
    private int appointmentsToday;
    private int waiting;
    private int completed;
    private int cancelled;
    private long revenue;
    private int lowStock;

    public DashboardSummary() {
    }

    public DashboardSummary(int patients, int appointmentsToday, int waiting,
                            int completed, int cancelled, long revenue, int lowStock) {
        this.patients = patients;
        this.appointmentsToday = appointmentsToday;
        this.waiting = waiting;
        this.completed = completed;
        this.cancelled = cancelled;
        this.revenue = revenue;
        this.lowStock = lowStock;
    }

    public int getPatients() {
        return patients;
    }

    public void setPatients(int patients) {
        this.patients = patients;
    }

    public int getAppointmentsToday() {
        return appointmentsToday;
    }

    public void setAppointmentsToday(int appointmentsToday) {
        this.appointmentsToday = appointmentsToday;
    }

    public int getWaiting() {
        return waiting;
    }

    public void setWaiting(int waiting) {
        this.waiting = waiting;
    }

    public int getCompleted() {
        return completed;
    }

    public void setCompleted(int completed) {
        this.completed = completed;
    }

    public int getCancelled() {
        return cancelled;
    }

    public void setCancelled(int cancelled) {
        this.cancelled = cancelled;
    }

    public long getRevenue() {
        return revenue;
    }

    public void setRevenue(long revenue) {
        this.revenue = revenue;
    }

    public int getLowStock() {
        return lowStock;
    }

    public void setLowStock(int lowStock) {
        this.lowStock = lowStock;
    }
}
