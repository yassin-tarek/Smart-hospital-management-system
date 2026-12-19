
-- =========================================
-- 1. DEPARTMENTS
-- =========================================
INSERT INTO department(name) VALUES
('Cardiology'),
('Pediatrics'),
('Dermatology'),
('Neurology'),
('Orthopedics'),
('General Medicine'),
('Dentistry');

-- =========================================
-- 2. DEMO USERS
-- Password hashes are placeholders.
-- Java DatabaseInitializer must create
-- real demo credentials.
-- =========================================
INSERT INTO app_user(
    username, password_hash, salt, full_name, role
) VALUES
('admin','H','S','Admin User','ADMIN'),
('recep','H','S','Hana Adel','RECEPTIONIST'),
('ahmed','H','S','Dr. Ahmed','DOCTOR'),
('sara','H','S','Dr. Sara','DOCTOR'),
('pharma','H','S','Omar Fathy','PHARMACIST'),
('account','H','S','Mai Samy','ACCOUNTANT');

-- =========================================
-- 3. ROLE PERMISSIONS
-- =========================================
INSERT INTO role_permission VALUES
('RECEPTIONIST','PATIENT_MANAGE'),
('RECEPTIONIST','APPOINTMENT_MANAGE'),
('RECEPTIONIST','QUEUE_MANAGE'),
('DOCTOR','CONSULTATION_MANAGE'),
('DOCTOR','QUEUE_CALL'),
('PHARMACIST','PHARMACY_MANAGE'),
('ACCOUNTANT','BILLING_MANAGE'),
('ACCOUNTANT','REPORT_VIEW'),
('ADMIN','ADMIN_MANAGE'),
('ADMIN','REPORT_VIEW');

-- =========================================
-- 4. APP SETTINGS
-- =========================================
INSERT INTO app_setting VALUES
('max_missed_calls','3');

-- =========================================
-- 5. DOCTORS
-- =========================================
INSERT INTO doctor(
    user_id, department_id, phone, specialty,
    consultation_fee, slot_minutes
) VALUES
(3,1,'01000000003','Cardiologist',50000,30),
(4,2,'01000000004','Pediatrician',40000,20);

-- =========================================
-- 6. DOCTOR SCHEDULES
-- =========================================
INSERT INTO doctor_schedule(
    doctor_id, day_of_week, start_time, end_time
) VALUES
(1,3,'09:00','15:00'),
(2,3,'10:00','16:00');

-- =========================================
-- 7. PATIENTS
-- =========================================
INSERT INTO patient(
    full_name, phone, address, date_of_birth,
    emergency_name, emergency_phone, allergies
) VALUES
('Mona Hassan','01012345678','Smouha, Alexandria',
 '1992-03-14','Hassan Ali','01011111111','Penicillin'),

('Omar Ali','01024567890','Sidi Gaber',
 '2005-07-02','Ali Omar','01022222222',NULL),

('Nour Samir','01037891234','Miami',
 '1980-05-12','Samir Adel','01033333333',NULL);

-- =========================================
-- 8. MEDICATIONS
-- =========================================
INSERT INTO medication(
    name, category, stock_qty, reorder_level, unit_price
) VALUES
('Paracetamol 500mg','Analgesic',100,30,800),
('Amoxicillin 250mg','Antibiotic',50,25,2400),
('Omeprazole 20mg','Gastro',0,15,1800);

-- =========================================
-- 9. SERVICES
-- =========================================
INSERT INTO service_item(name,price) VALUES
('ECG',25000),
('Blood test',15000);

-- =========================================
-- 10. APPOINTMENTS
-- =========================================
INSERT INTO appointment(
    patient_id, doctor_id, start_at, end_at,
    status, created_by
) VALUES
(1,1,'2026-12-16T09:00','2026-12-16T09:30','COMPLETED',2),
(2,2,'2026-12-16T10:00','2026-12-16T10:20','BOOKED',2);

-- =========================================
-- 11. QUEUE ENTRY
-- =========================================
INSERT INTO queue_entry(
    appointment_id, queue_date, token_no,
    status, checked_in_at
) VALUES
(1,'2026-12-16',14,'DONE','2026-12-16T08:50');

-- =========================================
-- 12. CONSULTATION
-- =========================================
INSERT INTO consultation(
    appointment_id, systolic, diastolic,
    heart_rate, temperature, oxygen,
    diagnosis, started_at, completed_at
) VALUES
(1,120,80,76,36.6,98,'Tension headache',
 '2026-12-16T09:02','2026-12-16T09:25');

-- =========================================
-- 13. MEDICAL TEST
-- =========================================
INSERT INTO medical_test(consultation_id,test_name)
VALUES (1,'ECG');

-- =========================================
-- 14. PRESCRIPTION
-- =========================================
INSERT INTO prescription(consultation_id,status)
VALUES (1,'DISPENSED');

-- =========================================
-- 15. PRESCRIPTION ITEM
-- =========================================
INSERT INTO prescription_item(
    prescription_id, medication_id, dosage,
    frequency, duration_days, quantity
) VALUES
(1,1,'500 mg','Twice daily',10,20);

-- =========================================
-- 16. DISPENSE RECORD
-- =========================================
INSERT INTO dispense_record(
    prescription_item_id, pharmacist_id, quantity
) VALUES
(1,5,20);

-- =========================================
-- 17. INVOICE
-- =========================================
INSERT INTO invoice(
    patient_id, appointment_id, discount, created_by
) VALUES
(1,1,5000,6);

-- =========================================
-- 18. INVOICE ITEMS
-- =========================================
INSERT INTO invoice_item(
    invoice_id, item_type, description,
    quantity, unit_price, dispense_id
) VALUES
(1,'CONSULTATION','Consultation fee',1,50000,NULL),
(1,'SERVICE','ECG',1,25000,NULL),
(1,'MEDICATION','Paracetamol 500mg',20,800,1);

-- =========================================
-- 19. PAYMENT
-- =========================================
INSERT INTO payment(
    invoice_id, amount, method, request_token, received_by
) VALUES
(1,40000,'CASH','demo-token-1',6);

-- =========================================
-- 20. ACTIVITY LOG
-- =========================================
INSERT INTO activity_log(user_id,action,details)
VALUES (6,'PAYMENT','INV-2026-0001');
