
package com.careflow.service.impl;

import com.careflow.dao.AppointmentDao;
import com.careflow.dao.QueueDao;
import com.careflow.database.TransactionManager;
import com.careflow.exception.BusinessRuleException;
import com.careflow.exception.ValidationException;
import com.careflow.model.Appointment;
import com.careflow.model.QueueEntry;
import com.careflow.model.enums.AppointmentStatus;
import com.careflow.model.enums.Priority;
import com.careflow.model.enums.QueueStatus;
import com.careflow.service.QueueService;

import java.time.LocalDate;
import java.util.List;

public class QueueServiceImpl implements QueueService {

    private final TransactionManager tm;
    private final QueueDao queueDao;
    private final AppointmentDao appointmentDao;

    public QueueServiceImpl(TransactionManager tm) {
        this(tm, new QueueDao(), new AppointmentDao());
    }

    public QueueServiceImpl(
            TransactionManager tm,
            QueueDao queueDao,
            AppointmentDao appointmentDao) {

        this.tm = tm;
        this.queueDao = queueDao;
        this.appointmentDao = appointmentDao;
    }

    // 1. Check in a patient
    @Override
    public QueueEntry checkIn(int appointmentId) {

        if (appointmentId <= 0) {
            throw new ValidationException("Choose a valid appointment.");
        }

        return tm.write(connection -> {

            Appointment appointment = appointmentDao
                    .findById(connection, appointmentId)
                    .orElseThrow(() ->
                            new BusinessRuleException("Appointment not found."));

            if (appointment.getStatus() != AppointmentStatus.BOOKED) {
                throw new BusinessRuleException(
                        "Only booked appointments can check in.");
            }

            LocalDate today = LocalDate.now();

            if (!appointment.getStartAt().toLocalDate().equals(today)) {
                throw new BusinessRuleException(
                        "Only today's appointments can check in.");
            }

            int tokenNo = queueDao.getNextTokenNumber(connection, today);

            queueDao.insert(
                    connection,
                    appointmentId,
                    today,
                    tokenNo,
                    Priority.NORMAL,
                    QueueStatus.WAITING
            );

            int updated = appointmentDao.updateStatus(
                    connection,
                    appointmentId,
                    AppointmentStatus.BOOKED,
                    AppointmentStatus.CHECKED_IN
            );

            if (updated != 1) {
                throw new BusinessRuleException(
                        "Appointment status changed. Please try again.");
            }

            return queueDao.findByAppointmentId(connection, appointmentId)
                    .orElseThrow(() ->
                            new BusinessRuleException(
                                    "Could not create the queue entry."));
        });
    }

    // 2. Get today's queue
    @Override
    public List<QueueEntry> getDailyQueue() {

        return tm.read(connection ->
                queueDao.findByDate(connection, LocalDate.now()));
    }

    // 3. Get today's queue with patient and doctor details
    @Override
    public List<QueueDao.QueueDisplayRow> getDailyQueueDetails() {

        return tm.read(connection ->
                queueDao.findDailyQueueDetails(
                        connection,
                        LocalDate.now()
                )
        );
    }

    // 4. Call the next waiting patient
    @Override
    public void callNextPatient(int doctorId) {

        if (doctorId <= 0) {
            throw new ValidationException("Choose a valid doctor.");
        }

        tm.write(connection -> {

            QueueEntry next = queueDao
                    .findNextWaitingForDoctor(
                            connection, doctorId, LocalDate.now())
                    .orElseThrow(() ->
                            new BusinessRuleException(
                                    "There are no waiting patients."));

            int updated = queueDao.updateStatus(
                    connection,
                    next.getId(),
                    QueueStatus.WAITING,
                    QueueStatus.CALLED
            );

            if (updated != 1) {
                throw new BusinessRuleException(
                        "Could not call the patient. Please try again.");
            }

            return null;
        });
    }

    // 5. Start a consultation
    @Override
    public void startConsultation(int queueEntryId) {

        if (queueEntryId <= 0) {
            throw new ValidationException("Choose a valid queue entry.");
        }

        tm.write(connection -> {

            QueueEntry entry = queueDao.findById(connection, queueEntryId)
                    .orElseThrow(() ->
                            new BusinessRuleException(
                                    "Queue entry not found."));

            if (!entry.getStatus().equals(QueueStatus.CALLED.name())) {
                throw new BusinessRuleException(
                        "Only called patients can start consultation.");
            }

            Appointment appointment = appointmentDao
                    .findById(connection, entry.getAppointmentId())
                    .orElseThrow(() ->
                            new BusinessRuleException("Appointment not found."));

            int queueUpdated = queueDao.updateStatus(
                    connection,
                    queueEntryId,
                    QueueStatus.CALLED,
                    QueueStatus.IN_CONSULTATION
            );

            if (queueUpdated != 1) {
                throw new BusinessRuleException(
                        "Could not start consultation.");
            }

            int appointmentUpdated = appointmentDao.updateStatus(
                    connection,
                    appointment.getId(),
                    AppointmentStatus.CHECKED_IN,
                    AppointmentStatus.IN_PROGRESS
            );

            if (appointmentUpdated != 1) {
                throw new BusinessRuleException(
                        "Could not update appointment status.");
            }

            return null;
        });
    }

    // 6. Skip a patient
    @Override
    public void skipPatient(int queueEntryId) {

        if (queueEntryId <= 0) {
            throw new ValidationException("Choose a valid queue entry.");
        }

        tm.write(connection -> {

            QueueEntry entry = queueDao.findById(connection, queueEntryId)
                    .orElseThrow(() ->
                            new BusinessRuleException(
                                    "Queue entry not found."));

            if (!entry.getStatus().equals(QueueStatus.WAITING.name())
                    && !entry.getStatus().equals(QueueStatus.CALLED.name())) {

                throw new BusinessRuleException(
                        "Only waiting or called patients can be skipped.");
            }

            int updated = queueDao.skipAndIncrementMissedCalls(
                    connection, queueEntryId);

            if (updated != 1) {
                throw new BusinessRuleException(
                        "Could not skip this patient.");
            }

            return null;
        });
    }

    // 7. Complete a consultation
    @Override
    public void completePatient(int queueEntryId) {

        if (queueEntryId <= 0) {
            throw new ValidationException("Choose a valid queue entry.");
        }

        tm.write(connection -> {

            QueueEntry entry = queueDao.findById(connection, queueEntryId)
                    .orElseThrow(() ->
                            new BusinessRuleException(
                                    "Queue entry not found."));

            if (!entry.getStatus().equals(
                    QueueStatus.IN_CONSULTATION.name())) {

                throw new BusinessRuleException(
                        "Only patients in consultation can be completed.");
            }

            Appointment appointment = appointmentDao
                    .findById(connection, entry.getAppointmentId())
                    .orElseThrow(() ->
                            new BusinessRuleException("Appointment not found."));

            int queueUpdated = queueDao.updateStatus(
                    connection,
                    queueEntryId,
                    QueueStatus.IN_CONSULTATION,
                    QueueStatus.DONE
            );

            if (queueUpdated != 1) {
                throw new BusinessRuleException(
                        "Could not complete the queue entry.");
            }

            int appointmentUpdated = appointmentDao.updateStatus(
                    connection,
                    appointment.getId(),
                    AppointmentStatus.IN_PROGRESS,
                    AppointmentStatus.COMPLETED
            );

            if (appointmentUpdated != 1) {
                throw new BusinessRuleException(
                        "Could not complete the appointment.");
            }

            return null;
        });
    }
}
