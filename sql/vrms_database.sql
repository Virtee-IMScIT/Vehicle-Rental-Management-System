-- ============================================================
-- Vehicle Rental Management System (VRMS) - database script
-- Target: MySQL 8.0.19+ (CHECK constraints need 8.0.16+, expression
--         defaults need 8.0.13+). Safe to run on a fresh server.
-- Usage : mysql -u <user> -p < sql/vrms_database.sql
--
-- All people, e-mail addresses, phone numbers and ID numbers below are
-- FICTIONAL demo data. Demo passwords are stored as BCrypt hashes.
-- Change or delete the demo accounts before any real use.
-- ============================================================

CREATE DATABASE IF NOT EXISTS vrms_db
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE vrms_db;

-- ------------------------------------------------------------
-- users  (password column holds a 60-char BCrypt hash, never plain text)
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    username    VARCHAR(30)  NOT NULL,
    password    VARCHAR(100) NOT NULL,
    email       VARCHAR(100) NOT NULL,
    full_name   VARCHAR(100) NOT NULL,
    role        ENUM('ADMIN','STAFF','CUSTOMER') NOT NULL DEFAULT 'CUSTOMER',
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_login  TIMESTAMP NULL,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT uq_users_email    UNIQUE (email),
    INDEX idx_users_role (role)
) ENGINE=InnoDB;

-- ------------------------------------------------------------
-- vehicles
--   availability is the PHYSICAL state of the vehicle right now:
--     Available   = in the yard,  Rented = picked up and not yet returned,
--     Maintenance = a maintenance job is In Progress (or manually taken out of service).
--   Whether a vehicle can be booked for FUTURE dates is decided from the bookings
--   and maintenance_log date ranges, NOT from this column.
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS vehicles (
    vehicle_id    VARCHAR(20) PRIMARY KEY,
    vehicle_name  VARCHAR(100) NOT NULL,
    vehicle_type  ENUM('Car','Bike','SUV','Van','Truck') NOT NULL,
    brand         VARCHAR(50)  NOT NULL,
    model         VARCHAR(50)  NOT NULL,
    year          INT NOT NULL,
    color         VARCHAR(30),
    rent_per_day  DECIMAL(10,2) NOT NULL,
    availability  ENUM('Available','Rented','Maintenance') NOT NULL DEFAULT 'Available',
    fuel_type     ENUM('Petrol','Diesel','Electric','CNG') NOT NULL DEFAULT 'Petrol',
    seats         INT NOT NULL DEFAULT 5,
    description   TEXT,
    added_date    DATE NOT NULL DEFAULT (CURRENT_DATE),
    total_kms     DOUBLE NOT NULL DEFAULT 0,
    last_serviced DATE NULL,
    CONSTRAINT chk_vehicle_rent  CHECK (rent_per_day > 0),
    CONSTRAINT chk_vehicle_year  CHECK (year BETWEEN 1980 AND 2100),
    CONSTRAINT chk_vehicle_seats CHECK (seats BETWEEN 1 AND 60),
    INDEX idx_vehicles_availability (availability),
    INDEX idx_vehicles_type (vehicle_type)
) ENGINE=InnoDB;

-- ------------------------------------------------------------
-- customers  (one customer profile per login account)
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS customers (
    customer_id     INT AUTO_INCREMENT PRIMARY KEY,
    full_name       VARCHAR(100) NOT NULL,
    email           VARCHAR(100) NOT NULL,
    phone           VARCHAR(15)  NOT NULL,
    address         TEXT,
    license_no      VARCHAR(30)  NOT NULL,
    id_proof_type   VARCHAR(30),
    id_proof_no     VARCHAR(30),
    registered_date DATE NOT NULL DEFAULT (CURRENT_DATE),
    user_id         INT NULL,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_customers_email   UNIQUE (email),
    CONSTRAINT uq_customers_license UNIQUE (license_no),
    CONSTRAINT uq_customers_user    UNIQUE (user_id),
    CONSTRAINT fk_customers_user FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX idx_customers_phone (phone),
    INDEX idx_customers_name  (full_name)
) ENGINE=InnoDB;

-- ------------------------------------------------------------
-- bookings
--   total_rent = base_rent + weekend_surcharge - long_rental_discount
--   balance_due = total_rent + late_fine - (sum of VERIFIED payments)
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS bookings (
    booking_id           INT AUTO_INCREMENT PRIMARY KEY,
    customer_id          INT NOT NULL,
    vehicle_id           VARCHAR(20) NOT NULL,
    from_date            DATE NOT NULL,
    to_date              DATE NOT NULL,
    num_days             INT NOT NULL,
    base_rent            DECIMAL(12,2) NOT NULL DEFAULT 0,
    weekend_surcharge    DECIMAL(12,2) NOT NULL DEFAULT 0,
    long_rental_discount DECIMAL(12,2) NOT NULL DEFAULT 0,
    total_rent           DECIMAL(12,2) NOT NULL,
    advance_paid         DECIMAL(12,2) NOT NULL DEFAULT 0,
    advance_payment_mode ENUM('Cash','UPI') NOT NULL DEFAULT 'Cash',
    balance_due          DECIMAL(12,2) NOT NULL DEFAULT 0,
    late_fine            DECIMAL(12,2) NOT NULL DEFAULT 0,
    extra_days           INT NOT NULL DEFAULT 0,
    actual_return_date   DATE NULL,
    pickup_at            TIMESTAMP NULL,
    status               ENUM('Pending','Confirmed','Completed','Cancelled') NOT NULL DEFAULT 'Confirmed',
    booking_date         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    booked_by            INT NULL,
    notes                TEXT,
    CONSTRAINT fk_bookings_customer FOREIGN KEY (customer_id) REFERENCES customers(customer_id),
    CONSTRAINT fk_bookings_vehicle  FOREIGN KEY (vehicle_id)  REFERENCES vehicles(vehicle_id),
    CONSTRAINT fk_bookings_user     FOREIGN KEY (booked_by)   REFERENCES users(id),
    CONSTRAINT chk_booking_dates    CHECK (to_date > from_date),
    CONSTRAINT chk_booking_days     CHECK (num_days > 0),
    CONSTRAINT chk_booking_amounts  CHECK (total_rent >= 0 AND advance_paid >= 0 AND late_fine >= 0),
    INDEX idx_bookings_vehicle_dates (vehicle_id, from_date, to_date),
    INDEX idx_bookings_customer (customer_id),
    INDEX idx_bookings_status (status)
) ENGINE=InnoDB;

-- ------------------------------------------------------------
-- booking_days : one row per vehicle per rented night of every Pending/Confirmed
--   booking (from_date .. to_date - 1). The PRIMARY KEY (vehicle_id, night_date) makes
--   MySQL itself reject two overlapping bookings of the same vehicle, even when two
--   customers submit at exactly the same moment. Rows are removed when the booking is
--   cancelled or completed. A return day and the next pick-up day may be the same date.
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS booking_days (
    vehicle_id  VARCHAR(20) NOT NULL,
    night_date  DATE NOT NULL,
    booking_id  INT NOT NULL,
    PRIMARY KEY (vehicle_id, night_date),
    CONSTRAINT fk_bdays_vehicle FOREIGN KEY (vehicle_id) REFERENCES vehicles(vehicle_id),
    CONSTRAINT fk_bdays_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE,
    INDEX idx_bdays_booking (booking_id)
) ENGINE=InnoDB;

-- ------------------------------------------------------------
-- payments
--   is_verified = 0 : amount was only declared by a customer (not yet
--                     confirmed by staff/admin). It does NOT reduce balance_due.
--   txn_ref         : unique per submission - stops the same payment being
--                     inserted twice (double click / retry).
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS payments (
    payment_id   INT AUTO_INCREMENT PRIMARY KEY,
    booking_id   INT NOT NULL,
    amount       DECIMAL(12,2) NOT NULL,
    payment_mode ENUM('Cash','Card','UPI','NetBanking') NOT NULL DEFAULT 'Cash',
    payment_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    received_by  INT NULL,
    remarks      VARCHAR(255),
    is_verified  BOOLEAN NOT NULL DEFAULT TRUE,
    txn_ref      VARCHAR(64) NULL,
    CONSTRAINT fk_payments_booking FOREIGN KEY (booking_id)  REFERENCES bookings(booking_id),
    CONSTRAINT fk_payments_user    FOREIGN KEY (received_by) REFERENCES users(id),
    CONSTRAINT chk_payment_amount  CHECK (amount > 0),
    CONSTRAINT uq_payments_txn_ref UNIQUE (txn_ref),
    INDEX idx_payments_booking (booking_id)
) ENGINE=InnoDB;

-- ------------------------------------------------------------
-- maintenance_log
--   An OPEN job (Scheduled / In Progress) blocks bookings from start_date until its
--   expected_end_date (never earlier than today), or without limit when it has no
--   expected end date. A Completed job blocks nothing any more.
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS maintenance_log (
    log_id           INT AUTO_INCREMENT PRIMARY KEY,
    vehicle_id       VARCHAR(20) NOT NULL,
    maintenance_type VARCHAR(100) NOT NULL,
    description      TEXT,
    cost             DECIMAL(12,2) NOT NULL DEFAULT 0,
    start_date       DATE NOT NULL,
    expected_end_date DATE NULL,
    end_date         DATE NULL,
    technician       VARCHAR(100),
    status           ENUM('Scheduled','In Progress','Completed') NOT NULL DEFAULT 'Scheduled',
    logged_by_name   VARCHAR(100),
    logged_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_maint_vehicle FOREIGN KEY (vehicle_id) REFERENCES vehicles(vehicle_id),
    CONSTRAINT chk_maint_cost   CHECK (cost >= 0),
    CONSTRAINT chk_maint_dates  CHECK (end_date IS NULL OR end_date >= start_date),
    CONSTRAINT chk_maint_expected CHECK (expected_end_date IS NULL OR expected_end_date >= start_date),
    INDEX idx_maint_vehicle_status (vehicle_id, status)
) ENGINE=InnoDB;

-- ============================================================
-- DEMO DATA (fictional). INSERT IGNORE keeps the script re-runnable
-- without overwriting anything you changed.
--
-- Demo logins (CHANGE THESE for anything beyond a local demo):
--   admin      / Admin@123     (ADMIN)
--   staff1     / Staff@123     (STAFF)
--   staff2     / Staff@123     (STAFF)
--   customer1  / Cust@1234     (CUSTOMER)
--   customer2  / Cust@1234     (CUSTOMER)
-- ============================================================
INSERT IGNORE INTO users (username, password, email, full_name, role) VALUES
('admin',     '$2y$10$z.h0ITtm4UBPja9Vdlghs.JNZs7aY4dVqVEmpUIY.lQaKuYNsKv2K', 'admin@example.com',     'Demo Admin',        'ADMIN'),
('staff1',    '$2y$10$QwS80IaWblN.FQ3qbmoNde/OQ3EASj7qPAkYnfCwMr0qz9LS9I9si', 'staff1@example.com',    'Demo Staff One',    'STAFF'),
('staff2',    '$2y$10$QwS80IaWblN.FQ3qbmoNde/OQ3EASj7qPAkYnfCwMr0qz9LS9I9si', 'staff2@example.com',    'Demo Staff Two',    'STAFF'),
('customer1', '$2y$10$9LUnscBsqr2SizGYEwFIgO86B56NYO1GH4xRWVA8aFcqXThJ8H06e', 'customer1@example.com', 'Demo Customer One', 'CUSTOMER'),
('customer2', '$2y$10$9LUnscBsqr2SizGYEwFIgO86B56NYO1GH4xRWVA8aFcqXThJ8H06e', 'customer2@example.com', 'Demo Customer Two', 'CUSTOMER');

INSERT IGNORE INTO customers (full_name, email, phone, address, license_no, id_proof_type, id_proof_no, user_id)
SELECT 'Demo Customer One', 'customer1@example.com', '9000000001', '1 Sample Street, Demo City',
       'DEMO-LIC-0001', 'Aadhar', 'DEMO-ID-0001', id
FROM users WHERE username = 'customer1';

INSERT IGNORE INTO customers (full_name, email, phone, address, license_no, id_proof_type, id_proof_no, user_id)
SELECT 'Demo Customer Two', 'customer2@example.com', '9000000002', '2 Sample Street, Demo City',
       'DEMO-LIC-0002', 'PAN', 'DEMO-ID-0002', id
FROM users WHERE username = 'customer2';

INSERT IGNORE INTO vehicles
    (vehicle_id, vehicle_name, vehicle_type, brand, model, year, color, rent_per_day,
     availability, fuel_type, seats, description)
VALUES
('V001','Toyota Fortuner','SUV','Toyota','Fortuner',2022,'White',3500,'Available','Diesel',7,'Premium SUV'),
('V002','Honda City','Car','Honda','City VX',2021,'Silver',1500,'Available','Petrol',5,'Sedan'),
('V003','Royal Enfield','Bike','Royal Enfield','Classic 350',2023,'Black',800,'Available','Petrol',2,'Classic bike'),
('V004','Maruti Swift','Car','Maruti','Swift ZXI',2020,'Red',1000,'Available','Petrol',5,'Hatchback'),
('V005','Hero Splendor','Bike','Hero','Splendor Plus',2022,'Blue',500,'Available','Petrol',2,'Commuter bike'),
('V006','Mahindra Scorpio','SUV','Mahindra','Scorpio N',2023,'Grey',2800,'Available','Diesel',8,'8-seater SUV'),
('V007','Tata Nexon EV','Car','Tata','Nexon EV Prime',2023,'Blue',2000,'Available','Electric',5,'Electric SUV'),
('V008','Bajaj Pulsar','Bike','Bajaj','Pulsar NS200',2021,'Black',600,'Available','Petrol',2,'Sports bike'),
('V009','Force Traveller','Van','Force','Traveller 12',2020,'White',4500,'Available','Diesel',12,'12-seater'),
('V010','Ashok Leyland Dost','Truck','Ashok Leyland','Dost Strong',2021,'Orange',6000,'Available','Diesel',2,'Light truck');

-- PRICING RULES (implemented in com.vrms.util.PricingEngine):
--   Weekend +200 per Saturday/Sunday | more than 5 days: -10% of base rent | late return +500 per extra day
