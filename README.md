# Vehicle Rental Management System (VRMS)

<<<<<<< HEAD
A desktop application for running a small vehicle-rental business, built with **Java Swing** and **MySQL**
(JDBC) using an **MVC + DAO** structure. Three roles — **Admin**, **Staff** and **Customer** — share one
database; customers can register, browse vehicles and book them, staff handle pick-ups, returns and payments,
and the admin manages users, the fleet, maintenance and reports.

> College project (Java 2). This version (v6.1) is the final stabilisation of v6, which was itself a security,
> correctness and presentation pass over the original v5; the existing features and the Swing look-and-feel were kept.
> See [`docs/CHANGES.md`](docs/CHANGES.md) for exactly what changed and [`docs/TESTING.md`](docs/TESTING.md)
> for what has and has **not** been tested.

## Problem statement
Small rental shops still track vehicles, customers, bookings and payments in notebooks or spreadsheets. That
leads to double-booked vehicles, wrong price calculations (weekend rates, long-rental discounts, late fines),
lost payment records and no quick view of revenue. VRMS keeps all of this in one database with role-based access.

## Objectives
- Manage customers, vehicles, bookings, payments and maintenance in one place.
- Calculate rent automatically (weekend surcharge, long-rental discount, late-return fine).
- Keep booking, payment and vehicle-status data consistent (database transactions).
- Give each role only the access it needs, enforced in the data-access layer.
- Store passwords securely and keep database credentials out of the source code.

## Features by module
| Module | What it does |
|---|---|
| Authentication | Login with captcha, BCrypt-hashed passwords, 5-attempt/60-second lock-out, customer self-registration, change own password (current password required) |
| Admin dashboard | Statistics, user management (add/edit/deactivate/reset password), links to all modules |
| Staff dashboard | View customers/vehicles/payments, create bookings for customers, confirm pick-up, complete returns (late fine), reports |
| Customer dashboard | Browse available vehicles, book with price preview, view/cancel own bookings, own bills, edit own profile |
| Customer management | Add / edit / search / soft-delete (admin); read-only for staff |
| Vehicle management | Add / edit / filter / delete (admin); deletion is refused for vehicles with booking or maintenance history |
| Booking management | Date validation, **date-based availability** (future bookings of a vehicle that is out today), overlap check enforced by the database, server-side price calculation, cancel, pick-up, complete with fine |
| Payment management | Cash / Card / UPI / NetBanking, partial payments, outstanding-balance check, duplicate protection, verification of customer-declared payments |
| Maintenance | Scheduled → In Progress → Completed (transitions validated); jobs have a period (optional expected end), cannot overlap bookings, and block bookings for that period; vehicle status follows the job automatically |
| Billing | Text bill per booking (verified payments, amounts awaiting verification, balance due) |
| Reports | Revenue by vehicle type for a date range, vehicle usage, booking list, maintenance cost |

### Pricing rules (`PricingEngine`)
- Weekend surcharge: **+₹200** for every Saturday/Sunday inside the rental period
- Long rental: **10 % off the base rent** when the rental is **more than 5 days**
- Late return: **₹500 per extra day** after the booked return date
- Number of days = return date − pick-up date (at least 1)

### How availability works
A vehicle is bookable for a period when **no other Pending/Confirmed booking shares a night with it** and **no open
maintenance job covers it** — decided from the real dates, never from the vehicle's status alone.
- A booking occupies the nights *pick-up date … return date − 1*. A vehicle returned on the 10th can be picked up by
  the next customer on the 10th.
- The vehicle's **status is now only its physical state**: *Rented* = picked up and not yet returned (set when staff
  confirm pick-up, cleared on return), *Maintenance* = a job is In Progress (or an admin took it out of service by hand),
  otherwise *Available*. A vehicle that is *Rented* today can still be booked for later dates.
- The Customer Dashboard has From/To fields; the list shows, for exactly those dates, **Available / Reserved / Maintenance**,
  and the booking dialog re-checks the chosen dates live. The staff booking form shows the same check.
- Maintenance: Scheduled → In Progress → Completed only. A job cannot be created or started if a booking falls inside its
  period, a vehicle that is out on rent cannot be started on maintenance, and a job without an expected end date blocks
  bookings until it is completed. Completing a job that overran into a booking still succeeds but warns staff which bookings clash.
- **Concurrency:** every booking runs in one transaction that first locks the vehicle row and re-reads bookings/maintenance
  with locking reads; in addition the table `booking_days` has `PRIMARY KEY (vehicle_id, night_date)`, so MySQL itself rejects
  two overlapping bookings even if the application check were bypassed. Deadlock victims are retried automatically.

### About payments (please read)
This is a **demonstration** system — no real money moves and no payment gateway is integrated.
- A customer who books and presses *"I have paid"* only **declares** a payment. It is stored as
  **awaiting verification** and does **not** reduce the balance until staff/admin press *Verify* on the Payments screen
  (or *Reject* if the money never arrived).
- Payments entered by staff/admin are stored as verified.
- The UPI dialog shows the payment details and a standard `upi://pay?...` link. It does **not** draw a QR code
  (the old mock QR pattern was removed because it was not scannable; a real one needs a QR library — see Future enhancements).
- The payee details shown to customers (`demo.rental@example`, "Demo Bank (fictional)") are fictional placeholders in `CustomerDashboard.java`.
- Refunds are not handled by the system; cancelling a booking says so.

## Technology stack
Java 11+ (developed and compiled with JDK 21), Swing (Nimbus look-and-feel), MySQL 8.0.19+,
JDBC with MySQL Connector/J 8.0.33, Bouncy Castle `bcprov` 1.77 (BCrypt), no build tool needed (plain `javac`).

## Architecture and project structure
```
Vehicle-Rental-Management-System/
├── src/com/vrms/
│   ├── main/       MainApp                       entry point, start-up checks, global error handler
│   ├── gui/        Swing screens (View)          LoginFrame, Dashboard, StaffDashboard, CustomerDashboard, ...
│   ├── dao/        Data access + business rules  UserDAO, CustomerDAO, VehicleDAO, BookingDAO, PaymentDAO, MaintenanceDAO
│   ├── model/      Plain data classes            User, Customer, Vehicle, Booking, Payment, MaintenanceLog
│   ├── database/   DBConfig, DBConnection        configuration + connections (no credentials in code)
│   └── util/       PasswordUtil, PricingEngine, Validator, SessionManager, LoginThrottle, BillGenerator, ...
├── sql/vrms_database.sql          schema, constraints, indexes, fictional demo data
├── pom.xml                        Maven build (see "Build with Maven")
├── config/db.properties.example   copy to config/db.properties and edit
├── lib/                           mysql-connector-j-8.0.33.jar, bcprov-1.77.jar
├── test/TestRunner.java           self-contained tests, no database needed
├── test/IntegrationTest.java      database-backed tests incl. concurrent bookings (needs MySQL)
├── docs/                          CHANGES.md, TESTING.md
├── screenshots/                   add your screenshots here
├── build.sh / run.sh / run-tests.sh / run-integration-tests.sh   (Linux/macOS)      build.bat / run.bat   (Windows)
├── .gitignore   LICENSE   README.md
```
**Flow:** `gui` → `dao` → MySQL. The GUI collects input and shows results; the DAO layer validates input,
checks the logged-in user's role and ownership, and runs each multi-table change in one transaction.
Hiding a button is never the only protection.

### Who can do what (enforced in the DAO layer)
| Action | Admin | Staff | Customer |
|---|:-:|:-:|:-:|
| Manage users, reset passwords | ✔ | – | – |
| Add / edit / delete vehicles | ✔ | – | – |
| Add / edit / delete customers | ✔ | – (read only) | own profile only |
| Browse vehicles | ✔ | ✔ | ✔ |
| Create bookings | – | ✔ (any customer) | ✔ (own only) |
| View bookings | all | all | own only |
| Cancel booking | ✔ | ✔ | own only, before pick-up |
| Confirm pick-up / complete return | ✔ | ✔ | – |
| Record / verify payments | ✔ | ✔ | – |
| View payments | all | all | own bookings only |
| Maintenance, reports | ✔ | ✔ | – |

## Database design
Seven tables (InnoDB, utf8mb4), all with primary keys, foreign keys, `CHECK` constraints and indexes — see `sql/vrms_database.sql`.

| Table | Purpose | Key points |
|---|---|---|
| `users` | Login accounts | unique username/email, `password` = BCrypt hash, role `ADMIN/STAFF/CUSTOMER`, `is_active` |
| `customers` | Customer profiles | unique email & licence no., unique `user_id` → `users` (one profile per login), soft delete via `is_active` |
| `vehicles` | Fleet | type, rent/day (> 0), availability `Available/Rented/Maintenance`, fuel, seats |
| `bookings` | Rentals | FK customer/vehicle/user, `to_date > from_date`, price breakdown, `late_fine`, `balance_due`, `pickup_at`, status |
| `booking_days` | One row per vehicle per rented night | **PRIMARY KEY (vehicle_id, night_date)** → the database rejects overlapping bookings; removed on cancel/complete |
| `payments` | Money received | FK booking, amount > 0, mode, `is_verified`, unique `txn_ref` (duplicate guard) |
| `maintenance_log` | Workshop jobs | FK vehicle, cost ≥ 0, `end_date ≥ start_date`, optional `expected_end_date`, status |

Relationships: `users 1—0..1 customers`, `customers 1—* bookings`, `vehicles 1—* bookings`, `bookings 1—* booking_days`, `bookings 1—* payments`, `vehicles 1—* maintenance_log`.
`balance_due = total_rent + late_fine − (sum of verified payments)`.

## Installation requirements
- JDK 11 or newer (`javac -version`)
- MySQL Server 8.0.19 or newer (or XAMPP/MariaDB recent enough for `CHECK` constraints and `DEFAULT (CURRENT_DATE)` — MySQL 8 is the tested-for target)
- Nothing else: both required JARs are in `lib/`

## Setup (step by step)
1. **Create the database and demo data** (use a MySQL account that may create databases):
   ```bash
   mysql -u root -p < sql/vrms_database.sql
   ```
   (or open the file in MySQL Workbench / phpMyAdmin and run it). It is safe on a fresh server and can be re-run;
   it uses `CREATE ... IF NOT EXISTS` and `INSERT IGNORE`.
   > Upgrading from v5 **or v6**? v6.1 adds the `booking_days` table and the `maintenance_log.expected_end_date` column
   > (and v5 also stored plain-text passwords). There is no migration script: drop the old demo database
   > (`DROP DATABASE vrms_db;`) and run the new script. Existing demo bookings are not carried over.
2. **(Recommended) create a dedicated MySQL user** instead of using `root`:
   ```sql
   CREATE USER 'vrms_app'@'localhost' IDENTIFIED BY 'choose-a-strong-password';
   GRANT SELECT, INSERT, UPDATE, DELETE ON vrms_db.* TO 'vrms_app'@'localhost';
   ```
3. **Configure the connection** — copy the example file and edit it:
   ```bash
   cp config/db.properties.example config/db.properties      # Windows: copy ...
   ```
   ```properties
   db.url=jdbc:mysql://localhost:3306/vrms_db?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true
   db.user=vrms_app
   db.password=choose-a-strong-password
   ```
   or set the environment variables `VRMS_DB_URL`, `VRMS_DB_USER`, `VRMS_DB_PASSWORD` (they override the file).
   `config/db.properties` is in `.gitignore` — never commit it. `useSSL=false` / `allowPublicKeyRetrieval=true` are for a local development server only.
4. **Build and run**
   ```bash
   ./build.sh && ./run.sh          # Linux / macOS
   build.bat  &  run.bat           # Windows
   ```
   Without the scripts:
   ```bash
   javac -encoding UTF-8 -cp "lib/*" -d bin $(find src -name "*.java")
   java -cp "bin:lib/*" com.vrms.main.MainApp        # Windows: use ; instead of :
   ```
   If the database cannot be reached or is not configured, the app shows a message saying what to fix and exits.
5. **Run the tests**
   - Without a database: `./run-tests.sh` (logic, validation, permissions, configuration, bills).
   - With MySQL: `./run-integration-tests.sh` — booking, overlap, maintenance, cancel, complete, availability and
     **real concurrent booking attempts**. It only creates and deletes rows carrying a random tag, but a scratch database is
     recommended: `sed 's/vrms_db/vrms_test/g' sql/vrms_database.sql | mysql -u root -p`, then point `db.url` at `vrms_test`.
     Without a reachable database it prints `SKIPPED` and exits with code 2 — it never pretends to have tested anything.

### Build with Maven (optional)
`pom.xml` is included (Java 11, MySQL Connector/J 8.0.33, Bouncy Castle `bcprov-jdk18on` 1.77, sources in `src/`):
```bash
mvn clean package
java -jar target/vehicle-rental-management-system-6.1.jar     # run from the project folder; jars are copied to target/lib
```
The `build.sh` / `build.bat` scripts need no Maven. **Note:** the pom could not be run where this version was prepared
(no Maven, no network) — it is checked only for well-formed XML; if `mvn clean package` reports a problem, use the scripts.

## Demo logins (fictional accounts — local demo only)
| Role | Username | Password |
|---|---|---|
| Admin | `admin` | `Admin@123` |
| Staff | `staff1`, `staff2` | `Staff@123` |
| Customer | `customer1`, `customer2` | `Cust@1234` |

The passwords are stored as BCrypt hashes in the SQL file. Change or delete these accounts before any real use
(Admin → User Management → Change password). The login screen needs the captcha shown on it.
New passwords must be at least 8 characters with letters and digits.

## Screenshots
No screenshots are committed yet — see [`screenshots/README.md`](screenshots/README.md) for the suggested list.
Add yours after running the app.

## Known limitations
- Availability is decided from booking and maintenance **dates**. If a customer returns **late**, the next customer's
  booking (which started after the booked return date) may clash in real life — the system only warns when completing
  a maintenance job that overran, it does not automatically re-assign vehicles.
- A maintenance job **without an expected end date** blocks the vehicle for all later dates until it is completed;
  a vehicle an admin sets to *Maintenance* by hand (no job) is treated as out of service for every new booking.
- Pick-up can only be confirmed from the booking's start date until its return date, and only if the vehicle is back.
- Demo payments only: no gateway, no QR image, no refunds. Payment dialogs show fictional payee details.
- Late fine (₹500/day), weekend surcharge and discount are constants in `PricingEngine`, not settings.
- The login lock-out is in memory (per running application), which suits a desktop app but is not a server-grade rate limiter.
- Passwords can be reset only by an admin (no e-mail based reset); e-mail addresses are not verified.
- The windows are resizable with minimum sizes, but the layouts were not redesigned.
- Needs MySQL 8.0.19+ semantics; the SQL script and DAO queries have **not been run against a real MySQL server in the
  environment where this version was prepared** (see `docs/TESTING.md`). Please follow the manual checklist there.

## Future enhancements
- Real, scannable UPI QR codes (add a QR library such as ZXing) and a real payment gateway with server-side confirmation
- Date-range availability calendar so a vehicle can be booked for future dates without blocking today
- Editable pricing rules, refunds, invoices as PDF, e-mail/SMS notifications
- Unit/integration tests against a disposable MySQL (for example Testcontainers) and a CI workflow
- Packaging as a runnable JAR / installer

## Author and project information
- Author: `<Your Name>` — `<Your College / Course>` — Java 2 project
- Version: 6.1 (final stabilisation of v6: date-based availability, maintenance rules, concurrency-safe booking)
- Licence: MIT (see `LICENSE`; bundled libraries keep their own licences)
=======
## About the Project
Vehicle Rental Management System is a Java-based desktop application designed to manage vehicle rentals efficiently. It helps administrators, staff, and customers manage vehicles, bookings, rental charges, and payments.

## Technologies Used
- Java
- Java Swing (GUI)
- MySQL
- JDBC
- BCrypt Password Hashing

## Main Features
- Admin, Staff, and Customer login
- Vehicle management
- Customer management
- Vehicle availability checking
- Booking and rental management
- Rental charges and payment management
- Vehicle maintenance management
- Secure password hashing

## Installation and Setup
1. Clone or download this repository.
2. Open the project in your Java IDE.
3. Configure your MySQL database.
4. Update the database connection settings.
5. Add the required JDBC and BCrypt libraries.
6. Run the main application file.

## Project Purpose
This project was developed to understand Java desktop application development, database connectivity, authentication, and real-world vehicle rental management workflows.

## Author
Virtee Doshi
>>>>>>> af3e6ebdcea6fca9b3338ef8bd7dde5af111056e
