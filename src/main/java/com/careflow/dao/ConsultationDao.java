package com.careflow.dao;

import com.careflow.model.Consultation;
import com.careflow.model.ConsultationAppointmentView;
import com.careflow.model.MedicalTest;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public interface ConsultationDao extends Dao<Consultation> {
    Optional<Consultation> findByAppointment(Connection connection, int appointmentId) throws SQLException;
    List<Consultation> findByPatient(Connection connection, int patientId) throws SQLException;
    List<ConsultationAppointmentView> findActiveAppointments(Connection connection, Integer doctorUserId) throws SQLException;
    Optional<ConsultationAppointmentView> findAppointmentSummary(Connection connection, int appointmentId) throws SQLException;
    String getAppointmentStatus(Connection connection, int appointmentId) throws SQLException;
    void updateAppointmentStatus(Connection connection, int appointmentId, String status) throws SQLException;
    void markQueueDoneByAppointment(Connection connection, int appointmentId) throws SQLException;
    void markQueueInConsultationByAppointment(Connection connection, int appointmentId) throws SQLException;
    int insertTest(Connection connection, MedicalTest test) throws SQLException;
    List<MedicalTest> findTestsByConsultation(Connection connection, int consultationId) throws SQLException;
    List<MedicalTest> findPendingTests(Connection connection) throws SQLException;
    void updateTestResult(Connection connection, int testId, String result) throws SQLException;
}
