package com.careflow.model;

/** Read-only summary of an appointment ready for or in consultation. */
public record ConsultationAppointmentView(
        int appointmentId,
        int patientId,
        String patientName,
        String allergies,
        int doctorId,
        String doctorName,
        long consultationFee,
        String startAt,
        String status,
        Integer tokenNo
) {
    @Override
    public String toString() {
        String token = tokenNo != null ? "Token #" + tokenNo + " · " : "";
        return token + patientName + " — " + doctorName + " (" + status + ")";
    }
}
