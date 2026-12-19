package com.careflow.dao.jdbc;

import com.careflow.dao.ConsultationDao;
import com.careflow.model.Consultation;
import com.careflow.model.ConsultationAppointmentView;
import com.careflow.model.MedicalTest;
import com.careflow.model.VitalSigns;
import com.careflow.model.enums.TestStatus;
import com.careflow.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcConsultationDao extends AbstractJdbcDao<Consultation> implements ConsultationDao {

    @Override
    public int insert(Connection connection, Consultation c) throws SQLException {
        VitalSigns v = c.getVitals() == null ? new VitalSigns() : c.getVitals();
        String sql = """
                INSERT INTO consultation (
                    appointment_id, symptoms, systolic, diastolic, heart_rate,
                    temperature, oxygen, diagnosis, notes, started_at, completed_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        int id = insertAndGetId(connection, sql,
                c.getAppointmentId(),
                c.getSymptoms(),
                v.getSystolic(),
                v.getDiastolic(),
                v.getHeartRate(),
                v.getTemperature(),
                v.getOxygen(),
                c.getDiagnosis(),
                c.getNotes(),
                DateTimeUtil.toIso(c.getStartedAt()),
                DateTimeUtil.toIso(c.getCompletedAt()));
        c.setId(id);
        return id;
    }

    @Override
    public void update(Connection connection, Consultation c) throws SQLException {
        VitalSigns v = c.getVitals() == null ? new VitalSigns() : c.getVitals();
        String sql = """
                UPDATE consultation
                SET symptoms = ?, systolic = ?, diastolic = ?, heart_rate = ?,
                    temperature = ?, oxygen = ?, diagnosis = ?, notes = ?,
                    started_at = ?, completed_at = ?
                WHERE id = ?
                """;
        executeUpdate(connection, sql,
                c.getSymptoms(),
                v.getSystolic(),
                v.getDiastolic(),
                v.getHeartRate(),
                v.getTemperature(),
                v.getOxygen(),
                c.getDiagnosis(),
                c.getNotes(),
                DateTimeUtil.toIso(c.getStartedAt()),
                DateTimeUtil.toIso(c.getCompletedAt()),
                c.getId());
    }

    @Override
    public Optional<Consultation> findById(Connection connection, int id) throws SQLException {
        Optional<Consultation> found = queryOne(connection,
                "SELECT * FROM consultation WHERE id = ?", id);
        if (found.isPresent()) {
            Consultation c = found.get();
            c.setTests(findTestsByConsultation(connection, c.getId()));
        }
        return found;
    }

    @Override
    public List<Consultation> findAll(Connection connection) throws SQLException {
        List<Consultation> list = queryList(connection,
                "SELECT * FROM consultation ORDER BY started_at DESC");
        for (Consultation c : list) {
            c.setTests(findTestsByConsultation(connection, c.getId()));
        }
        return list;
    }

    @Override
    public Optional<Consultation> findByAppointment(Connection connection, int appointmentId)
            throws SQLException {
        Optional<Consultation> found = queryOne(connection,
                "SELECT * FROM consultation WHERE appointment_id = ?", appointmentId);
        if (found.isPresent()) {
            Consultation c = found.get();
            c.setTests(findTestsByConsultation(connection, c.getId()));
        }
        return found;
    }

    @Override
    public List<Consultation> findByPatient(Connection connection, int patientId)
            throws SQLException {
        String sql = """
                SELECT c.*
                FROM consultation c
                JOIN appointment a ON a.id = c.appointment_id
                WHERE a.patient_id = ?
                ORDER BY c.started_at DESC
                """;
        List<Consultation> list = queryList(connection, sql, patientId);
        for (Consultation c : list) {
            c.setTests(findTestsByConsultation(connection, c.getId()));
        }
        return list;
    }

    @Override
    public List<ConsultationAppointmentView> findActiveAppointments(
            Connection connection, Integer doctorUserId) throws SQLException {
        String baseSql = """
                SELECT a.id AS appointment_id,
                       a.patient_id,
                       p.full_name AS patient_name,
                       p.allergies,
                       a.doctor_id,
                       u.full_name AS doctor_name,
                       d.consultation_fee,
                       a.start_at,
                       a.status,
                       q.token_no
                FROM appointment a
                JOIN patient p ON p.id = a.patient_id
                JOIN doctor d ON d.id = a.doctor_id
                JOIN app_user u ON u.id = d.user_id
                LEFT JOIN queue_entry q ON q.appointment_id = a.id
                WHERE a.status IN ('CHECKED_IN', 'IN_PROGRESS', 'BOOKED')
                """;
        String sql = doctorUserId != null
                ? baseSql + " AND d.user_id = ? ORDER BY a.start_at ASC"
                : baseSql + " ORDER BY a.start_at ASC";
        List<ConsultationAppointmentView> rows = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            if (doctorUserId != null) {
                ps.setInt(1, doctorUserId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(mapAppointmentView(rs));
                }
            }
        }
        return rows;
    }

    @Override
    public Optional<ConsultationAppointmentView> findAppointmentSummary(
            Connection connection, int appointmentId) throws SQLException {
        String sql = """
                SELECT a.id AS appointment_id,
                       a.patient_id,
                       p.full_name AS patient_name,
                       p.allergies,
                       a.doctor_id,
                       u.full_name AS doctor_name,
                       d.consultation_fee,
                       a.start_at,
                       a.status,
                       q.token_no
                FROM appointment a
                JOIN patient p ON p.id = a.patient_id
                JOIN doctor d ON d.id = a.doctor_id
                JOIN app_user u ON u.id = d.user_id
                LEFT JOIN queue_entry q ON q.appointment_id = a.id
                WHERE a.id = ?
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, appointmentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapAppointmentView(rs));
                }
                return Optional.empty();
            }
        }
    }

    @Override
    public String getAppointmentStatus(Connection connection, int appointmentId)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT status FROM appointment WHERE id = ?")) {
            ps.setInt(1, appointmentId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("status") : null;
            }
        }
    }

    @Override
    public void updateAppointmentStatus(Connection connection, int appointmentId, String status)
            throws SQLException {
        executeUpdate(connection,
                "UPDATE appointment SET status = ? WHERE id = ?", status, appointmentId);
    }

    @Override
    public void markQueueDoneByAppointment(Connection connection, int appointmentId)
            throws SQLException {
        executeUpdate(connection,
                "UPDATE queue_entry SET status = 'DONE' WHERE appointment_id = ?", appointmentId);
    }

    @Override
    public void markQueueInConsultationByAppointment(Connection connection, int appointmentId)
            throws SQLException {
        executeUpdate(connection,
                "UPDATE queue_entry SET status = 'IN_CONSULTATION' WHERE appointment_id = ?",
                appointmentId);
    }

    @Override
    public int insertTest(Connection connection, MedicalTest test) throws SQLException {
        int id = insertAndGetId(connection,
                "INSERT INTO medical_test (consultation_id, test_name, status, result) VALUES (?, ?, ?, ?)",
                test.getConsultationId(),
                test.getTestName(),
                test.getStatus().name(),
                test.getResult());
        test.setId(id);
        return id;
    }

    @Override
    public List<MedicalTest> findTestsByConsultation(Connection connection, int consultationId)
            throws SQLException {
        List<MedicalTest> tests = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM medical_test WHERE consultation_id = ? ORDER BY id")) {
            ps.setInt(1, consultationId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    tests.add(mapTest(rs));
                }
            }
        }
        return tests;
    }

    @Override
    public List<MedicalTest> findPendingTests(Connection connection) throws SQLException {
        List<MedicalTest> tests = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM medical_test WHERE status = 'REQUESTED' ORDER BY id DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tests.add(mapTest(rs));
            }
        }
        return tests;
    }

    @Override
    public void updateTestResult(Connection connection, int testId, String result)
            throws SQLException {
        executeUpdate(connection,
                "UPDATE medical_test SET status = 'COMPLETED', result = ? WHERE id = ?",
                result, testId);
    }

    @Override
    protected Consultation mapRow(ResultSet rs) throws SQLException {
        VitalSigns vitals = new VitalSigns(
                getNullableInt(rs, "systolic"),
                getNullableInt(rs, "diastolic"),
                getNullableInt(rs, "heart_rate"),
                getNullableDouble(rs, "temperature"),
                getNullableInt(rs, "oxygen")
        );
        return new Consultation(
                rs.getInt("id"),
                rs.getInt("appointment_id"),
                rs.getString("symptoms"),
                vitals,
                rs.getString("diagnosis"),
                rs.getString("notes"),
                DateTimeUtil.parseDateTime(rs.getString("started_at")),
                DateTimeUtil.parseDateTime(rs.getString("completed_at")),
                new ArrayList<>()
        );
    }

    private static MedicalTest mapTest(ResultSet rs) throws SQLException {
        return new MedicalTest(
                rs.getInt("id"),
                rs.getInt("consultation_id"),
                rs.getString("test_name"),
                TestStatus.valueOf(rs.getString("status")),
                rs.getString("result")
        );
    }

    private static ConsultationAppointmentView mapAppointmentView(ResultSet rs)
            throws SQLException {
        return new ConsultationAppointmentView(
                rs.getInt("appointment_id"),
                rs.getInt("patient_id"),
                rs.getString("patient_name"),
                rs.getString("allergies"),
                rs.getInt("doctor_id"),
                rs.getString("doctor_name"),
                rs.getLong("consultation_fee"),
                rs.getString("start_at"),
                rs.getString("status"),
                getNullableInt(rs, "token_no")
        );
    }
}
