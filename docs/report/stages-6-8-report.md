# Stages 6–8 Implementation Report

**Project:** CareFlow — Smart Hospital Management System  
**Scope:** Implementation Roadmap Phases 6, 7, and 8  

---

## 1. Stage 6 — Consultation

### What was implemented
- **Models:** `VitalSigns`, `MedicalTest`, `Consultation`, `Prescription`, `PrescriptionItem`, `ConsultationAppointmentView`, `ActivityEntry`.
- **DAOs:** `ConsultationDao` / `JdbcConsultationDao`, `PrescriptionDao` / `JdbcPrescriptionDao`, `InvoiceDao` / `JdbcInvoiceDao`, `ActivityLogDao` / `JdbcActivityLogDao` (all extending `Dao<T>` / `AbstractJdbcDao<T>` and taking a caller-owned `Connection`).
- **Transaction infrastructure:** `ConnectionFactory`, `SqlWork<T>`, `TransactionManager` (fair `ReentrantLock` + commit/rollback + SQLite WAL/FK/IMMEDIATE settings).
- **Patterns:**
  - **Builder:** `InvoiceBuilder` validates patient, creator, non-negative fee/discount, and discount ≤ subtotal before producing an `Invoice`.
  - **Facade:** `ConsultationFacade.completeVisit(consultation, prescription)` executes all 6 steps inside **one** `TransactionManager.write(...)` block by calling DAOs directly:
    1. Insert/update `consultation` with vitals, symptoms, diagnosis, notes.
    2. Insert requested `medical_test` rows.
    3. Insert `prescription` and `prescription_item` rows (if any).
    4. Transition `appointment.status -> COMPLETED` and `queue_entry.status -> DONE`.
    5. Build and persist `invoice` + `invoice_item` (consultation fee).
    6. Record an `activity_log` entry.
  - Domain events (`APPOINTMENT`, `QUEUE`, `INVOICE`, `STOCK`) are published on `EventBus` **only after** commit succeeds.
- **UI:** `consultation.fxml` + `ConsultationController` (appointment selector, allergy warning banner, patient history list, vitals form, symptoms/diagnosis/notes, diagnostic tests + result dialog, prescription line builder, Start Visit / Save Draft / Complete Visit).

### Key test (`ConsultationFacadeTest`)
- Happy path: verifies appointment becomes `COMPLETED`, consultation + test + prescription persisted, invoice subtotal matches doctor fee, `EventBus` fires post-commit.
- **Forced failure midway:** inserts a consultation + medical test, then passes a prescription referencing nonexistent `medication_id = 9999` (FK violation). Asserts `DataAccessException` is thrown and **nothing** is saved (no consultation, no test, no invoice, appointment remains `BOOKED`).
- Validation & authorization: rejects out-of-range temperature/oxygen and unauthenticated callers.

---

## 2. Stage 7 — Pharmacy and Billing

### What was implemented
- **Models:** `DispenseRecord`, `Medication`, `ServiceItem`, `Payment`, `Invoice`, `InvoiceItem`, `InvoiceBalance`, `PendingPrescriptionView`, `PrescriptionItemView`, `InvoiceSummaryView`.
- **Utilities:** `Money` (integer piasters ↔ formatted `EGP` strings, rejecting >2 decimal places), `DateTimeUtil`.
- **DAOs:** `MedicationDao` / `JdbcMedicationDao`, `ServiceItemDao` / `JdbcServiceItemDao`, `PaymentDao` / `JdbcPaymentDao`.
- **Services & Proxies:**
  - `PharmacyService` interface, `PharmacyServiceImpl`, and `PharmacyServiceProxy` (guards every method with `Permission.PHARMACY_MANAGE`).
  - `BillingService` interface, `BillingServiceImpl`, and `BillingServiceProxy` (guards every method with `Permission.BILLING_MANAGE`).
- **Core rules:**
  - **Full or partial dispensing** executes in one transaction: validates status & remaining prescribed qty, performs atomic conditional `UPDATE medication SET stock_qty = stock_qty - ? WHERE id = ? AND stock_qty >= ? AND is_active = 1`, inserts `dispense_record`, adds a `MEDICATION` line item to the visit's invoice, transitions prescription status to `PARTIAL` or `DISPENSED`, and logs activity.
  - **Rejection** is allowed only while prescription status is `PENDING` and requires a non-blank reason.
  - **Payments** generate one UUID `request_token` per payment dialog (preventing double-click duplicates), reject overpayments inside the transaction (backed by `trg_no_overpay`), and reject discounts greater than subtotal or reducing total below already-paid amount.
- **UI:**
  - `pharmacy.fxml` + `PharmacyController` (Pending Prescriptions tab with partial/full dispense & reject; Inventory tab with search, low-stock count, add medication, restock).
  - `billing.fxml` + `BillingController` (Invoice list with search + status filter; detail KPIs; line items; payment history; Record Payment, Apply Discount, and New Invoice dialogs).

### Key tests (`PharmacyBillingServiceTest` & `ConcurrencyTest`)
- Partial dispense (`8/20` → stock `50→42`, status `PARTIAL`), rejection blocked after partial dispense, over-dispense rejected, final dispense (`12/20` → `DISPENSED`), invoice subtotal equals fee + dispensed meds.
- Seed invoice verification (`subtotal=91000`, `discount=5000`, `total=86000`, `remaining=46000`, `PARTIALLY_PAID`), overpayment rejected, duplicate `request_token` rejected, final payment settles to `PAID`.
- Proxy RBAC test confirms `RECEPTIONIST` gets `UnauthorizedException` on pharmacy & billing calls.
- **Scenario 3 (`CountDownLatch`, 10 threads):** 10 concurrent threads dispense 10 units each from stock=50 → **exactly 5 succeed, 5 rejected, final stock = 0** (never negative).
- **Scenario 4 (`CountDownLatch`, 10 threads):** 10 concurrent threads attempt full payment (46,000 piasters) on invoice #1 → **exactly 1 succeeds, 9 rejected, remaining = 0, status = `PAID`**.

---

## 3. Stage 8 — Reports and Finish

### What was implemented
- **Models:** `DashboardSummary`, `DailyCount`, `DailyRevenue`, `DepartmentBreakdown`.
- **DAO:** `ReportDao` / `JdbcReportDao` (read-only interface intentionally not extending `Dao<T>` to satisfy Interface Segregation Principle).
- **Service:** `ReportService` (dashboard summary & 7-day chart preview available to all logged-in users; revenue, outstanding total, daily counts, and department breakdown guarded by `Permission.REPORT_VIEW`).
- **UI:**
  - `dashboard.fxml` + `DashboardController` (7 live KPI cards, 7-day appointments `BarChart`, recent activity `TableView`, auto-refreshing via `EventBus` and unsubscribing on scene detach to prevent memory leaks).
  - `reports.fxml` + `ReportController` (date range pickers + Quick presets `Last 7d` / `Last 30d` / `This Year`, KPI cards, daily revenue `LineChart`, appointments `BarChart`, department breakdown `TableView`).
- **Wiring:** `AppContext` wires all DAOs, services, proxies, facade, `EventBus`, and controllers; `Screen` replaces placeholders for `OVERVIEW`, `CONSULTATIONS`, `PHARMACY`, `BILLING`, and `REPORTS`.

---

## 4. SOLID Principles Mapping

| Principle | Where Visible |
| --- | --- |
| **S**ingle Responsibility | DAOs only run SQL; services apply business rules; proxies only check permissions; controllers only coordinate UI. |
| **O**pen/Closed | Adding screens requires adding one enum entry in `Screen`; new observers subscribe to `EventBus` without modifying services. |
| **L**iskov Substitution | `PharmacyServiceProxy` / `BillingServiceProxy` drop in anywhere `PharmacyService` / `BillingService` is expected. |
| **I**nterface Segregation | `ReportDao` does not inherit write methods from `Dao<T>`; separate small DAO and service interfaces. |
| **D**ependency Inversion | Services depend on DAO interfaces, injected through constructors and wired solely in `AppContext`. |

---

## 5. Verification Status in This Local Environment

- **Verified locally (offline environment — no internet for Maven Central):**
  - `javac --release 25`: **93 main + 16 test non-JavaFX files compiled with exit code 0** (0 errors).
  - XML & binding validator: **all 8 FXML files** parsed cleanly with **0 missing `fx:id` or `#handler` bindings**.
  - Python `sqlite3` test against `schema.sql` + `seed.sql`: executed all Stage 6–8 DAO SQL queries, `invoice_balance` view, `trg_no_overpay`, `trg_no_overdispense`, FK rollback, and conditional stock update — **all passed**.
  - JVM unit test run (no external JARs): `PasswordHasherTest`, `RoleNavigationTest`, and `Money` assertions — **all passed**.
- **To run once connected to internet / with Maven + JDK 27:**
  ```powershell
  mvn clean compile
  mvn test-compile exec:java "-Dexec.mainClass=com.careflow.TestRunner" "-Dexec.classpathScope=test"
  mvn clean javafx:run
  ```
