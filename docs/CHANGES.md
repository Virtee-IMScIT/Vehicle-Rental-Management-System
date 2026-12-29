# Changes

## v6.1 (final stabilisation of v6)

Only the issues below were changed; UI design, features, security measures and the MVC + DAO structure are as in v6.

### 1. Future bookings / availability (was: a booking marked the whole vehicle "Rented" immediately)
- Availability is now decided from the real **dates**: no other Pending/Confirmed booking may share a night, and no open maintenance
  job may cover the period (`AvailabilityRules` = pure rules, `AvailabilityChecker` = loads the rows). A vehicle that is *Rented* today
  can be booked for non-overlapping later dates. Return day = next pick-up day is allowed.
- The vehicle's status is now its **physical** state: it becomes *Rented* only when staff confirm **pick-up**, and goes back when the booking
  is completed. Creating or cancelling a booking no longer touches it.
- **Database as final authority:** new table `booking_days` with `PRIMARY KEY (vehicle_id, night_date)`; one row per reserved night is inserted
  in the booking transaction and removed on cancel/complete. MySQL rejects overlapping reservations even under simultaneous requests.
- **Concurrency:** every booking/cancel/pick-up/complete/maintenance transaction locks the vehicle row first (fixed lock order) and uses
  locking reads (`SELECT … FOR UPDATE`) for the availability check, so a booking committed while another request waited is never missed
  (a plain read could use an older REPEATABLE-READ snapshot). Deadlock victims (MySQL error 1213) are retried up to 3 times.
- Customer Dashboard: From/To fields; the list shows **Available / Reserved / Maintenance for those dates**; the booking dialog is pre-filled
  and re-checks the dates live. Staff booking form: lists all vehicles and shows the same availability check; the old "status must be Available"
  rejections were removed. `VehicleDAO.getVehicleAvailability` / `checkAvailability` serve both screens.
- Pick-up may only be confirmed from the booking's start date until its return date, and only when the vehicle is back and not in maintenance.

### 2. Maintenance and vehicle availability
- Status transitions validated (`StatusRules`): Scheduled → In Progress → Completed; nothing else (e.g. Scheduled → Completed is refused).
- New optional **expected end date** (`maintenance_log.expected_end_date`, field in the add dialog, extra table column). An open job blocks bookings from its
  start until its expected end (never earlier than today) or, without one, until it is completed; Completed jobs block nothing.
- Creating or starting a job is refused when a booking falls inside its period (the message lists the bookings), and when the vehicle is out on rent.
- Completing a job first checks which bookings overlap its real period and **warns staff** (the completed work is still recorded).
- The vehicle's status is re-derived from the data in the same transaction after every change (`DaoSupport.syncVehicleStatus`), so it cannot be left
  stuck; a vehicle an admin set to Maintenance by hand is never released by an unrelated booking event. Manual "Maintenance" is refused while the vehicle has upcoming bookings.
- All of the above run in transactions with the vehicle-first lock order.

### 3. Other
- `pom.xml` added (build with Maven or with the existing scripts), `run-integration-tests.sh` added.
- `PricingEngine`, payments, BCrypt, login lock-out, role checks, customer isolation, SQL-injection protections and configuration handling: unchanged
  (all earlier tests still pass).

### Modified / new files in v6.1
Modified: `sql/vrms_database.sql`, `dao/BookingDAO`, `dao/DaoSupport`, `dao/MaintenanceDAO`, `dao/VehicleDAO`, `model/MaintenanceLog`,
`gui/BookingFrame`, `gui/CustomerDashboard`, `gui/MaintenanceFrame`, `test/TestRunner`, `README.md`, `.gitignore`, `docs/*`.
New: `dao/AvailabilityChecker`, `util/AvailabilityRules`, `util/StatusRules`, `test/IntegrationTest`, `run-integration-tests.sh`, `pom.xml`.

---

## v6 (changes from v5)

The package structure, Swing GUI design, MySQL database and the MVC + DAO architecture were kept.
No existing feature was removed.

## Security
| Area | Before (v5) | Now |
|---|---|---|
| Passwords | Plain text in MySQL; shown back to the user on registration; trimmed before checking | **BCrypt** (cost 10, random salt) via `PasswordUtil`; never stored, shown or logged; not trimmed; policy: ≥ 8 chars, letters + digits, ≤ 72 bytes |
| Demo accounts | `admin123`, `staff123`, `cust123` in the SQL file | New demo passwords, stored only as hashes (checked against an independent bcrypt implementation) |
| Change password | Any caller could set any user's password by id | `changeOwnPassword` (needs current password) and `adminResetPassword` (ADMIN only) |
| DB credentials | Hard-coded in `DBConnection.java` | `DBConfig`: env vars or `config/db.properties` (git-ignored), example file provided, clear error if missing |
| Login | Unlimited attempts, `java.util.Random` captcha | 5 failures → 60 s lock-out; `SecureRandom` captcha; same answer for unknown user / wrong password / inactive |
| SQL | PreparedStatement mostly; LIKE wildcards unescaped | PreparedStatement everywhere (checked by a test); LIKE input escaped; all inputs validated server-side |
| Authorization | Mostly GUI-level (hidden buttons) | Role + ownership checks inside every DAO method; customers can only read/cancel their own bookings and payments, edit only their own profile |
| Account takeover | A customer record was linked to a login **by e-mail match** (anyone could register with a victim's e-mail) | Removed; link is by `user_id` only |
| Admin safety | Could deactivate/demote themselves or the last admin | Refused |

## Database (`sql/vrms_database.sql`)
- Safe on a fresh server (`CREATE DATABASE/TABLE IF NOT EXISTS`, `INSERT IGNORE`), utf8mb4, InnoDB.
- Added `CHECK` constraints (dates, amounts, year, seats), unique keys (customer e-mail, licence, one profile per user, payment `txn_ref`), indexes on the columns used for joins/filters.
- Money columns are `DECIMAL`. New columns: `bookings.pickup_at`, `payments.is_verified`, `payments.txn_ref`.
- Realistic-looking personal sample data replaced by clearly fictional data (`@example.com`, `DEMO-LIC-0001`, `9000000001`).

## Transactions / consistency
One transaction (with row locks `SELECT ... FOR UPDATE`) for: customer registration (user + profile), booking creation (booking + advance payment [+ reserved nights, v6.1]), cancel, complete (booking + fine + balance + vehicle), payment recording/verification/rejection, and maintenance start/complete/delete (job + vehicle status).
Previously the shared connection was auto-committing, so failures could leave orphan users, a booking without its vehicle update, or a vehicle stuck in "Maintenance".

## Bugs fixed
- Staff booking screen priced bookings as `rent × days`, ignoring the weekend surcharge and long-rental discount (customer screen did apply them). Both now use `PricingEngine`, and the DAO **recalculates** the price itself.
- Number of days was typed separately from the dates and could disagree. It is now derived from the two dates.
- No validation that return > pick-up, pick-up not in the past, or that the vehicle was free for the dates; no overlap check.
- "Complete booking" in the staff screen ignored the late fine; both screens now share `BookingActions` (late fine, same rules).
- "Confirm Pickup" in the staff screen was a dummy (showed a message only); it now records `pickup_at`.
- Completing a booking *added* the fine to `balance_due` on top of an already-reduced value; `balance_due` is now always recomputed as `rent + fine − verified payments`.
- Payments could not be recorded against a completed booking (late fine could never be paid); payment amount was not checked against the outstanding balance; duplicates were possible.
- Advance recorded at booking was never written to the payments table.
- Deleting a maintenance job in progress left the vehicle stuck in "Maintenance"; completing a job set the vehicle Available even if another job was running.
- Vehicle list filtered by type hid rented/maintenance vehicles.
- Editing a CUSTOMER from User Management silently changed their role to STAFF/ADMIN (role list lacked CUSTOMER).
- Customer profile e-mail changes did not update the login e-mail; profile was saved before the password check failed.
- Reports: revenue table was laid out below the button bar (hidden), vehicle report re-read all bookings once per vehicle (and swallowed errors), a `ResultSet` was returned after its connection closed, vehicle revenue ignored late fines.
- Duplicate-licence/e-mail checks now exclude the record being edited.

## Payments
- The fake QR drawing was removed. The UPI dialog is labelled DEMONSTRATION, shows the payment details and a standard `upi://pay` link, and its button says *"I have paid (record as unverified)"*.
- Pressing it never marks money as received: customer-declared payments are `is_verified = 0` and do not reduce the balance until staff/admin verify (or reject) them on the Payments screen.
- Cash, Card, UPI, NetBanking; partial payments; outstanding-balance validation; duplicate protection (`txn_ref` + identical-payment window).
- Bank/UPI payee details in the customer screen are marked as fictional.

## UI / UX (design kept)
Confirmation dialogs for delete/cancel/verify/reject, clear success/error messages (business-rule problems show as warnings, database problems as errors), empty-state rows ("No payments recorded yet", "No bookings in this period"), password fields everywhere cleared after use, minimum window sizes and resizable login/register windows, "Change my password" button for admin and staff, sortable payments table, cancel button for staff bookings.

## Project structure
Added `config/`, `docs/`, `test/`, `screenshots/`, build/run scripts, `.gitignore`, `LICENSE`, `README.md`. Removed the old `COMMAND.txt`, `CHANGES_v2.md`, `README.txt` and compiled/IDE artefacts. New classes: `DBConfig`, `PasswordUtil`, `Validator`, `LoginThrottle`, `AccessDeniedException`, `DaoSupport`, `BookingActions`, `ChangePasswordDialog`.
