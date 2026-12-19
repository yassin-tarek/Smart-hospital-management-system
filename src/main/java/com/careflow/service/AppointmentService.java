package com.careflow.service;

import com.careflow.model.Appointment;
import com.careflow.model.TimeSlot;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * What the screens may ask of the appointment logic.
 *
 * AppointmentServiceImpl applies the rules. AppointmentServiceProxy checks
 * permissions and then forwards to it. Controllers depend only on this
 * interface, so they cannot tell the two apart.
 */
public interface AppointmentService {

    /** Slots of one doctor on one day. Slots that already started are left out. */
    List<TimeSlot> availableSlots(int doctorId, LocalDate date);

    Appointment book(int patientId, int doctorId,
                     LocalDateTime start, String reason);

    /** Books with the first active doctor of the department who is free then. */
    Appointment bookInDepartment(int patientId, int departmentId,
                                 LocalDateTime start, String reason);

    Appointment reschedule(int appointmentId, LocalDateTime newStart);

    void cancel(int appointmentId);

    void markNoShow(int appointmentId);

    /** Appointments starting in [from, to). */
    List<Appointment> findBetween(LocalDateTime from, LocalDateTime to);

    List<Appointment> findByDoctorBetween(
            int doctorId, LocalDateTime from, LocalDateTime to);

    List<Appointment> findByPatient(int patientId);
}
