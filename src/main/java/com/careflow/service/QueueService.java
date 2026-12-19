
package com.careflow.service;

import com.careflow.dao.QueueDao.QueueDisplayRow;
import com.careflow.model.QueueEntry;

import java.util.List;

public interface QueueService {

    QueueEntry checkIn(int appointmentId);

    List<QueueEntry> getDailyQueue();

    List<QueueDisplayRow> getDailyQueueDetails();

    void callNextPatient(int doctorId);

    void skipPatient(int queueEntryId);

    void completePatient(int queueEntryId);

    void startConsultation(int queueEntryId);
}
