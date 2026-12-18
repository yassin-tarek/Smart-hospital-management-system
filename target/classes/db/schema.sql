
PRAGMA foreign_keys = ON;

-- =========================================
-- 1. DEPARTMENT
-- =========================================
CREATE TABLE IF NOT EXISTS department (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE COLLATE NOCASE,
    description TEXT,
    is_active INTEGER NOT NULL DEFAULT 1
        CHECK (is_active IN (0,1))
);

-- =========================================
-- 2. APP USER
-- =========================================
CREATE TABLE IF NOT EXISTS app_user (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    username TEXT NOT NULL UNIQUE COLLATE NOCASE,
    password_hash TEXT NOT NULL,
    salt TEXT NOT NULL,
    full_name TEXT NOT NULL,
    role TEXT NOT NULL CHECK (
        role IN (
            'ADMIN','RECEPTIONIST','DOCTOR',
            'PHARMACIST','ACCOUNTANT'
        )
    ),
    is_active INTEGER NOT NULL DEFAULT 1
        CHECK (is_active IN (0,1)),
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================================
-- 3. ROLE PERMISSION
-- =========================================
CREATE TABLE IF NOT EXISTS role_permission (
    role TEXT NOT NULL,
    permission TEXT NOT NULL,
    PRIMARY KEY (role, permission)
);

-- =========================================
-- 4. APP SETTING
-- =========================================
CREATE TABLE IF NOT EXISTS app_setting (
    setting_key TEXT PRIMARY KEY,
    setting_value TEXT NOT NULL
);

-- =========================================
-- 5. DOCTOR
-- =========================================
CREATE TABLE IF NOT EXISTS doctor (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL UNIQUE REFERENCES app_user(id),
    department_id INTEGER NOT NULL REFERENCES department(id),
    phone TEXT NOT NULL,
    specialty TEXT NOT NULL,
    consultation_fee INTEGER NOT NULL CHECK (consultation_fee >= 0),
    slot_minutes INTEGER NOT NULL CHECK (slot_minutes BETWEEN 5 AND 120),
    is_active INTEGER NOT NULL DEFAULT 1
        CHECK (is_active IN (0,1))
);

-- =========================================
-- 6. DOCTOR SCHEDULE
-- =========================================
CREATE TABLE IF NOT EXISTS doctor_schedule (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    doctor_id INTEGER NOT NULL REFERENCES doctor(id),
    day_of_week INTEGER NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    start_time TEXT NOT NULL,
    end_time TEXT NOT NULL,
    UNIQUE (doctor_id, day_of_week, start_time),
    CHECK (end_time > start_time)
);

-- =========================================
-- 7. PATIENT
-- =========================================
CREATE TABLE IF NOT EXISTS patient (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    full_name TEXT NOT NULL COLLATE NOCASE,
    phone TEXT NOT NULL,
    address TEXT NOT NULL,
    date_of_birth TEXT NOT NULL,
    emergency_name TEXT NOT NULL,
    emergency_phone TEXT NOT NULL,
    allergies TEXT,
    is_active INTEGER NOT NULL DEFAULT 1
        CHECK (is_active IN (0,1)),
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (full_name, phone, date_of_birth)
);

-- =========================================
-- 8. APPOINTMENT
-- =========================================
CREATE TABLE IF NOT EXISTS appointment (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    patient_id INTEGER NOT NULL REFERENCES patient(id),
    doctor_id INTEGER NOT NULL REFERENCES doctor(id),
    start_at TEXT NOT NULL,
    end_at TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'BOOKED' CHECK (
        status IN (
            'BOOKED','CHECKED_IN','IN_PROGRESS',
            'COMPLETED','CANCELLED','NO_SHOW'
        )
    ),
    is_walk_in INTEGER NOT NULL DEFAULT 0
        CHECK (is_walk_in IN (0,1)),
    reason TEXT,
    created_by INTEGER NOT NULL REFERENCES app_user(id),
    CHECK (end_at > start_at)
);

-- =========================================
-- APPOINTMENT INDEXES
-- =========================================
CREATE UNIQUE INDEX IF NOT EXISTS ux_doctor_slot
ON appointment(doctor_id, start_at)
WHERE status NOT IN ('CANCELLED','NO_SHOW')
AND is_walk_in = 0;

CREATE UNIQUE INDEX IF NOT EXISTS ux_patient_slot
ON appointment(patient_id, start_at)
WHERE status NOT IN ('CANCELLED','NO_SHOW')
AND is_walk_in = 0;

-- =========================================
-- 9. QUEUE ENTRY
-- =========================================
CREATE TABLE IF NOT EXISTS queue_entry (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    appointment_id INTEGER NOT NULL UNIQUE REFERENCES appointment(id),
    queue_date TEXT NOT NULL,
    token_no INTEGER NOT NULL CHECK (token_no > 0),
    priority TEXT NOT NULL DEFAULT 'NORMAL'
        CHECK (priority IN ('NORMAL','HIGH','URGENT')),
    status TEXT NOT NULL DEFAULT 'WAITING'
        CHECK (
            status IN (
                'WAITING','CALLED','IN_CONSULTATION',
                'SKIPPED','DONE'
            )
        ),
    missed_calls INTEGER NOT NULL DEFAULT 0
        CHECK (missed_calls >= 0),
    checked_in_at TEXT NOT NULL,
    called_at TEXT,
    UNIQUE (queue_date, token_no)
);

-- =========================================
-- 10. CONSULTATION
-- =========================================
CREATE TABLE IF NOT EXISTS consultation (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    appointment_id INTEGER NOT NULL UNIQUE REFERENCES appointment(id),
    symptoms TEXT,
    systolic INTEGER CHECK (systolic > 0),
    diastolic INTEGER CHECK (diastolic > 0),
    heart_rate INTEGER CHECK (heart_rate > 0),
    temperature REAL CHECK (temperature BETWEEN 30 AND 45),
    oxygen INTEGER CHECK (oxygen BETWEEN 0 AND 100),
    diagnosis TEXT,
    notes TEXT,
    started_at TEXT NOT NULL,
    completed_at TEXT
);

-- =========================================
-- 11. MEDICAL TEST
-- =========================================
CREATE TABLE IF NOT EXISTS medical_test (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    consultation_id INTEGER NOT NULL REFERENCES consultation(id),
    test_name TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'REQUESTED'
        CHECK (status IN ('REQUESTED','COMPLETED')),
    result TEXT
);

-- =========================================
-- 12. MEDICATION
-- =========================================
CREATE TABLE IF NOT EXISTS medication (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE COLLATE NOCASE,
    category TEXT NOT NULL,
    stock_qty INTEGER NOT NULL CHECK (stock_qty >= 0),
    reorder_level INTEGER NOT NULL CHECK (reorder_level >= 0),
    unit_price INTEGER NOT NULL CHECK (unit_price >= 0),
    is_active INTEGER NOT NULL DEFAULT 1
        CHECK (is_active IN (0,1))
);

-- =========================================
-- 13. PRESCRIPTION
-- =========================================
CREATE TABLE IF NOT EXISTS prescription (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    consultation_id INTEGER NOT NULL UNIQUE REFERENCES consultation(id),
    status TEXT NOT NULL DEFAULT 'PENDING'
        CHECK (
            status IN ('PENDING','PARTIAL','DISPENSED','REJECTED')
        ),
    rejection_reason TEXT,
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================================
-- 14. PRESCRIPTION ITEM
-- =========================================
CREATE TABLE IF NOT EXISTS prescription_item (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    prescription_id INTEGER NOT NULL REFERENCES prescription(id),
    medication_id INTEGER NOT NULL REFERENCES medication(id),
    dosage TEXT NOT NULL,
    frequency TEXT NOT NULL,
    duration_days INTEGER NOT NULL CHECK (duration_days > 0),
    instructions TEXT,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    UNIQUE (prescription_id, medication_id)
);

-- =========================================
-- 15. DISPENSE RECORD
-- =========================================
CREATE TABLE IF NOT EXISTS dispense_record (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    prescription_item_id INTEGER NOT NULL REFERENCES prescription_item(id),
    pharmacist_id INTEGER NOT NULL REFERENCES app_user(id),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    dispensed_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================================
-- 16. SERVICE ITEM
-- =========================================
CREATE TABLE IF NOT EXISTS service_item (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE,
    price INTEGER NOT NULL CHECK (price >= 0)
);

-- =========================================
-- 17. INVOICE
-- =========================================
CREATE TABLE IF NOT EXISTS invoice (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    patient_id INTEGER NOT NULL REFERENCES patient(id),
    appointment_id INTEGER UNIQUE REFERENCES appointment(id),
    discount INTEGER NOT NULL DEFAULT 0 CHECK (discount >= 0),
    created_by INTEGER NOT NULL REFERENCES app_user(id),
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================================
-- 18. INVOICE ITEM
-- =========================================
CREATE TABLE IF NOT EXISTS invoice_item (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    invoice_id INTEGER NOT NULL REFERENCES invoice(id),
    item_type TEXT NOT NULL
        CHECK (item_type IN ('CONSULTATION','SERVICE','MEDICATION')),
    description TEXT NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price INTEGER NOT NULL CHECK (unit_price >= 0),
    dispense_id INTEGER UNIQUE REFERENCES dispense_record(id)
);

-- =========================================
-- 19. PAYMENT
-- =========================================
CREATE TABLE IF NOT EXISTS payment (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    invoice_id INTEGER NOT NULL REFERENCES invoice(id),
    amount INTEGER NOT NULL CHECK (amount > 0),
    method TEXT NOT NULL CHECK (method IN ('CASH','CARD','INSURANCE')),
    request_token TEXT NOT NULL UNIQUE,
    received_by INTEGER NOT NULL REFERENCES app_user(id),
    paid_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================================
-- 20. ACTIVITY LOG
-- =========================================
CREATE TABLE IF NOT EXISTS activity_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER REFERENCES app_user(id),
    action TEXT NOT NULL,
    details TEXT,
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================================
-- INVOICE BALANCE VIEW
-- =========================================
CREATE VIEW IF NOT EXISTS invoice_balance AS
SELECT
    invoice_id,
    patient_id,
    subtotal,
    discount,
    subtotal - discount AS total,
    paid,
    subtotal - discount - paid AS remaining,
    CASE
        WHEN subtotal - discount - paid <= 0 THEN 'PAID'
        WHEN paid = 0 THEN 'UNPAID'
        ELSE 'PARTIALLY_PAID'
    END AS status
FROM (
    SELECT
        i.id AS invoice_id,
        i.patient_id,
        i.discount,
        (
            SELECT COALESCE(SUM(quantity * unit_price), 0)
            FROM invoice_item x
            WHERE x.invoice_id = i.id
        ) AS subtotal,
        (
            SELECT COALESCE(SUM(amount), 0)
            FROM payment p
            WHERE p.invoice_id = i.id
        ) AS paid
    FROM invoice i
);

-- =========================================
-- NO OVERPAYMENT TRIGGER
-- =========================================
CREATE TRIGGER IF NOT EXISTS trg_no_overpay
BEFORE INSERT ON payment
WHEN NEW.amount > (
    SELECT remaining
    FROM invoice_balance
    WHERE invoice_id = NEW.invoice_id
)
BEGIN
    SELECT RAISE(ABORT, 'Payment exceeds remaining balance');
END;

-- =========================================
-- NO OVERDISPENSING TRIGGER
-- =========================================
CREATE TRIGGER IF NOT EXISTS trg_no_overdispense
BEFORE INSERT ON dispense_record
WHEN NEW.quantity + (
    SELECT COALESCE(SUM(quantity), 0)
    FROM dispense_record
    WHERE prescription_item_id = NEW.prescription_item_id
) > (
    SELECT quantity
    FROM prescription_item
    WHERE id = NEW.prescription_item_id
)
BEGIN
    SELECT RAISE(ABORT, 'Quantity exceeds prescription');
END;
