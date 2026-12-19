package com.careflow.service.proxy;

import com.careflow.exception.UnauthorizedException;
import com.careflow.model.Appointment;
import com.careflow.model.TimeSlot;
import com.careflow.model.enums.Permission;
import com.careflow.service.AccessControl;
import com.careflow.service.AppointmentService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Proxy pattern: stands in for the real service and checks the permission
 * before forwarding the call. The business code never mentions permissions.
 *
 * Changing appointments needs APPOINTMENT_MANAGE.
 * Reading the schedule needs only a logged-in user, because doctors
 * must see their own day too.
 */
public class AppointmentServiceProxy implements AppointmentService {

    private final AppointmentService real;
    private final AccessControl access;

    public AppointmentServiceProxy(AppointmentService real, AccessControl access) {
        this.real = real;
        this.access = access;
    }

    @Override
    public List<TimeSlot> availableSlots(int doctorId, LocalDate date) {
        requireLoggedIn();
        return real.availableSlots(doctorId, date);
    }

    @Override
    public Appointment book(int patientId, int doctorId,
                            LocalDateTime start, String reason) {
        access.require(Permission.APPOINTMENT_MANAGE);
        return real.book(patientId, doctorId, start, reason);
    }

    @Override
    public Appointment bookInDepartment(int patientId, int departmentId,
                                        LocalDateTime start, String reason) {
        access.require(Permission.APPOINTMENT_MANAGE);
        return real.bookInDepartment(patientId, departmentId, start, reason);
    }

    @Override
    public Appointment reschedule(int appointmentId, LocalDateTime newStart) {
        access.require(Permission.APPOINTMENT_MANAGE);
        return real.reschedule(appointmentId, newStart);
    }

    @Override
    public void cancel(int appointmentId) {
        access.require(Permission.APPOINTMENT_MANAGE);
        real.cancel(appointmentId);
    }

    @Override
    public void markNoShow(int appointmentId) {
        access.require(Permission.APPOINTMENT_MANAGE);
        real.markNoShow(appointmentId);
    }

    @Override
    public List<Appointment> findBetween(LocalDateTime from, LocalDateTime to) {
        requireLoggedIn();
        return real.findBetween(from, to);
    }

    @Override
    public List<Appointment> findByDoctorBetween(
            int doctorId, LocalDateTime from, LocalDateTime to) {
        requireLoggedIn();
        return real.findByDoctorBetween(doctorId, from, to);
    }

    @Override
    public List<Appointment> findByPatient(int patientId) {
        requireLoggedIn();
        return real.findByPatient(patientId);
    }

    // An empty list means "any logged-in user" in AccessControl.canAny.
    private void requireLoggedIn() {
        if (!access.canAny(List.of())) {
            throw new UnauthorizedException("Please log in first.");
        }
    }
}
