import com.vrms.dao.*;
import com.vrms.database.DBConnection;
import com.vrms.model.*;
import com.vrms.util.*;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * DATABASE-BACKED integration tests for the booking / maintenance / availability rules, including real concurrent
 * booking attempts. They need a running MySQL with sql/vrms_database.sql loaded and config/db.properties (or the
 * VRMS_DB_* variables) pointing at it.  Run with:  ./run-integration-tests.sh
 *
 * Safety: the test only creates and deletes its OWN rows (vehicle ids / usernames / e-mails carry a random tag),
 * but use a scratch database anyway:
 *     sed 's/vrms_db/vrms_test/g' sql/vrms_database.sql | mysql -u root -p      (and point db.url at vrms_test)
 *
 * Exit code: 0 = all passed, 1 = a check failed, 2 = no database reachable (nothing was tested).
 */
public class IntegrationTest {

    static int passed = 0, failed = 0;
    static final String TAG = Long.toString(System.nanoTime() % 1_000_000_000L, 36).toUpperCase();
    static final LocalDate TODAY = LocalDate.now();

    static int staffUser, userA, userB, custA, custB;
    static final String V_MAIN = "IT" + TAG + "M", V_RENT = "IT" + TAG + "R", V_MAINT = "IT" + TAG + "T",
                        V_CONC = "IT" + TAG + "C", V_AVAIL = "IT" + TAG + "A", V_LATE = "IT" + TAG + "L";

    static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("  PASS  " + name); }
        else    { failed++; System.out.println("  FAIL  " + name); }
    }
    static LocalDate d(int n) { return TODAY.plusDays(n); }

    // ── helpers ──────────────────────────────────────────────
    static void as(int userId, String role) {
        SessionManager.logout();
        SessionManager.login(new User(userId, "it_" + role.toLowerCase() + userId, "it@example.test", "IT " + role, role, true));
    }
    static int book(int customerId, String vehicle, LocalDate f, LocalDate t) throws Exception {
        Booking b = new Booking();
        b.setCustomerId(customerId); b.setVehicleId(vehicle);
        b.setFromDate(f.toString()); b.setToDate(t.toString()); b.setAdvancePaid(100);
        return new BookingDAO().createBooking(b, "Cash", UUID.randomUUID().toString());
    }
    /** @return the VRMSException message, "" if nothing was thrown, or the class name of any other exception */
    static String attempt(Callable<?> c) {
        try { c.call(); return ""; }
        catch (VRMSException e) { return e.getMessage(); }
        catch (Exception e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    }
    static boolean refused(Callable<?> c) { return !attempt(c).isEmpty(); }

    static String scalar(String sql, Object... p) throws SQLException {
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < p.length; i++) ps.setObject(i + 1, p[i]);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getString(1) : null; }
        }
    }
    static void exec(String sql, Object... p) throws SQLException {
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < p.length; i++) ps.setObject(i + 1, p[i]);
            ps.executeUpdate();
        }
    }
    static String vStatus(String v) throws SQLException { return scalar("SELECT availability FROM vehicles WHERE vehicle_id = ?", v); }
    static int nights(String v) throws SQLException { return Integer.parseInt(scalar("SELECT COUNT(*) FROM booking_days WHERE vehicle_id = ?", v)); }
    static int activeBookings(String v) throws SQLException { return Integer.parseInt(scalar("SELECT COUNT(*) FROM bookings WHERE vehicle_id = ? AND status IN ('Pending','Confirmed')", v)); }
    static String bStatus(int id) throws SQLException { return scalar("SELECT status FROM bookings WHERE booking_id = ?", id); }
    static boolean bookable(String v, LocalDate f, LocalDate t) throws Exception {
        for (VehicleDAO.VehicleAvailability a : new VehicleDAO().getVehicleAvailability(f.toString(), t.toString()))
            if (a.vehicle.getVehicleId().equals(v)) return a.bookable;
        throw new IllegalStateException("vehicle missing from availability list: " + v);
    }
    static MaintenanceLog job(String v, LocalDate start, LocalDate expectedEnd) {
        MaintenanceLog m = new MaintenanceLog();
        m.setVehicleId(v); m.setMaintenanceType("Oil Change"); m.setDescription("it"); m.setCost(10);
        m.setStartDate(start.toString()); m.setExpectedEndDate(expectedEnd == null ? "" : expectedEnd.toString());
        return m;
    }
    static int lastJobId(String v) throws SQLException { return Integer.parseInt(scalar("SELECT MAX(log_id) FROM maintenance_log WHERE vehicle_id = ?", v)); }

    // ── setup / cleanup (direct SQL, only touches rows tagged with TAG) ──
    static int insertUser(String name, String role) throws SQLException {
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO users (username, password, email, full_name, role) VALUES (?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name); ps.setString(2, PasswordUtil.hash("Test-pass-1".toCharArray()));
            ps.setString(3, name + "@example.test"); ps.setString(4, "IT " + name); ps.setString(5, role);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) { k.next(); return k.getInt(1); }
        }
    }
    static int insertCustomer(String name, int userId) throws SQLException {
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO customers (full_name, email, phone, address, license_no, user_id) VALUES (?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, "IT " + name); ps.setString(2, name + "@example.test"); ps.setString(3, "9000000000");
            ps.setString(4, "it"); ps.setString(5, "IT-" + TAG + "-" + name); ps.setInt(6, userId);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) { k.next(); return k.getInt(1); }
        }
    }
    static void insertVehicle(String id) throws SQLException {
        exec("INSERT INTO vehicles (vehicle_id, vehicle_name, vehicle_type, brand, model, year, rent_per_day, availability, fuel_type, seats) " +
             "VALUES (?, 'IT vehicle', 'Car', 'IT', 'IT', 2022, 1000, 'Available', 'Petrol', 4)", id);
    }
    static void setup() throws SQLException {
        staffUser = insertUser("it_staff_" + TAG, "STAFF");
        userA = insertUser("it_a_" + TAG, "CUSTOMER"); userB = insertUser("it_b_" + TAG, "CUSTOMER");
        custA = insertCustomer("it_a_" + TAG, userA);   custB = insertCustomer("it_b_" + TAG, userB);
        for (String v : new String[]{V_MAIN, V_RENT, V_MAINT, V_CONC, V_AVAIL, V_LATE}) insertVehicle(v);
    }
    static void cleanup() {
        String like = "IT" + TAG + "%";
        try {
            exec("DELETE FROM payments WHERE booking_id IN (SELECT booking_id FROM bookings WHERE vehicle_id LIKE ?)", like);
            exec("DELETE FROM booking_days WHERE vehicle_id LIKE ?", like);
            exec("DELETE FROM bookings WHERE vehicle_id LIKE ?", like);
            exec("DELETE FROM maintenance_log WHERE vehicle_id LIKE ?", like);
            exec("DELETE FROM vehicles WHERE vehicle_id LIKE ?", like);
            exec("DELETE FROM customers WHERE email LIKE ?", "it\\_%\\_" + TAG + "@example.test");
            exec("DELETE FROM users WHERE username LIKE ?", "it\\_%\\_" + TAG);
        } catch (SQLException e) { System.out.println("  (cleanup problem: " + e.getMessage() + ")"); }
        SessionManager.logout();
    }

    public static void main(String[] args) throws Exception {
        String problem = DBConnection.checkConnection();
        if (problem != null) {
            System.out.println("SKIPPED - no database reachable, NOTHING WAS TESTED:\n" + problem);
            System.exit(2);
        }
        try {
            setup();
            t1_bookAvailableVehicle();
            t2_rentedVehicleFutureBooking();
            t3_overlappingBookings();
            t4_maintenanceConflicts();
            t5_cancel();
            t6_complete();
            t7_concurrent();
            t8_availabilityAfterChanges();
        } finally {
            cleanup();
        }
        System.out.println("\n" + passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    // 1 ───────────────────────────────────────────────────────
    static void t1_bookAvailableVehicle() throws Exception {
        System.out.println("[1. Book an available vehicle]");
        as(staffUser, "STAFF");
        int id = book(custA, V_MAIN, d(10), d(13));
        check("booking created", id > 0);
        check("status Confirmed", "Confirmed".equals(bStatus(id)));
        check("3 nights reserved in booking_days", nights(V_MAIN) == 3);
        check("vehicle is still physically 'Available'", "Available".equals(vStatus(V_MAIN)));
        check("price was calculated by the server (total_rent > 0)", Double.parseDouble(scalar("SELECT total_rent FROM bookings WHERE booking_id = ?", id)) > 0);
        check("staff-entered advance stored as a VERIFIED payment", "1".equals(scalar("SELECT is_verified FROM payments WHERE booking_id = ?", id)));

        as(userA, "CUSTOMER");
        int own = book(custA, V_AVAIL, d(40), d(42));
        check("customer can book for themselves", own > 0);
        check("customer's advance is stored UNVERIFIED", "0".equals(scalar("SELECT is_verified FROM payments WHERE booking_id = ?", own)));
        check("customer cannot book for another customer", throwsAccessDenied(() -> book(custB, V_AVAIL, d(50), d(52))));
        as(userB, "CUSTOMER");
        check("customer cannot cancel someone else's booking", throwsAccessDenied(() -> { new BookingDAO().cancelBooking(own); return null; }));
        check("customer cannot read someone else's bookings", throwsAccessDenied(() -> new BookingDAO().getBookingsByCustomer(custA)));
        as(staffUser, "STAFF");
        new BookingDAO().cancelBooking(own);                 // free V_AVAIL for test 8
    }
    static boolean throwsAccessDenied(Callable<?> c) {
        try { c.call(); return false; } catch (AccessDeniedException e) { return true; } catch (Exception e) { return false; }
    }

    // 2 ───────────────────────────────────────────────────────
    static void t2_rentedVehicleFutureBooking() throws Exception {
        System.out.println("[2. Globally 'Rented' vehicle, non-overlapping future dates]");
        as(staffUser, "STAFF");
        int out = book(custA, V_RENT, d(0), d(2));
        new BookingDAO().confirmPickup(out);
        check("vehicle is 'Rented' after pick-up", "Rented".equals(vStatus(V_RENT)));
        check("availability list: NOT bookable for the dates it is out", !bookable(V_RENT, d(0), d(1)));
        check("availability list: bookable for later dates although 'Rented' today", bookable(V_RENT, d(10), d(12)));
        as(userB, "CUSTOMER");
        int later = book(custB, V_RENT, d(10), d(12));
        check("customer B can book the 'Rented' vehicle for non-overlapping future dates", later > 0);
        check("vehicle is still 'Rented' (physical state)", "Rented".equals(vStatus(V_RENT)));
        check("overlapping the current rental is refused", refused(() -> book(custB, V_RENT, d(1), d(3))));
        as(staffUser, "STAFF");
        check("the future booking cannot be picked up before its start date", attempt(() -> { new BookingDAO().confirmPickup(later); return null; }).contains("starts on"));
    }

    // 3 ───────────────────────────────────────────────────────
    static void t3_overlappingBookings() throws Exception {
        System.out.println("[3. Overlapping bookings are rejected]  (V_MAIN already has " + d(10) + " .. " + d(13) + ")");
        as(staffUser, "STAFF");
        check("partial overlap at the end rejected", refused(() -> book(custB, V_MAIN, d(12), d(15))));
        check("partial overlap at the start rejected", refused(() -> book(custB, V_MAIN, d(9), d(11))));
        check("identical dates rejected", refused(() -> book(custB, V_MAIN, d(10), d(13))));
        check("enclosed dates rejected", refused(() -> book(custB, V_MAIN, d(11), d(12))));
        check("enclosing dates rejected", refused(() -> book(custB, V_MAIN, d(5), d(20))));
        check("nothing was written by the rejected attempts (still 3 nights, 1 booking)", nights(V_MAIN) == 3 && activeBookings(V_MAIN) == 1);
        check("back-to-back booking (pick-up on the return day) accepted", book(custB, V_MAIN, d(13), d(15)) > 0);
        check("booking ending on the first pick-up day accepted", book(custB, V_MAIN, d(8), d(10)) > 0);
        check("7 nights reserved in total", nights(V_MAIN) == 7);
        // database-level authority: the booking_days key rejects a duplicate night even if the application check were bypassed
        boolean pkRejects = false;
        try { exec("INSERT INTO booking_days (vehicle_id, night_date, booking_id) SELECT vehicle_id, night_date, booking_id FROM booking_days WHERE vehicle_id = ? LIMIT 1", V_MAIN); }
        catch (SQLException e) { pkRejects = e.getErrorCode() == 1062; }
        check("database itself rejects a second reservation of an already reserved night (error 1062)", pkRejects);
    }

    // 4 ───────────────────────────────────────────────────────
    static void t4_maintenanceConflicts() throws Exception {
        System.out.println("[4. Maintenance conflicts]");
        as(staffUser, "STAFF");
        MaintenanceDAO md = new MaintenanceDAO();
        check("scheduling maintenance over an existing booking is rejected (mentions the booking)",
              attempt(() -> md.addLog(job(V_MAIN, d(11), d(12)), false)).contains("booking #"));
        check("open-ended maintenance starting before an existing booking is rejected", refused(() -> md.addLog(job(V_MAIN, d(5), null), false)));

        check("maintenance in a free period can be scheduled", md.addLog(job(V_MAINT, d(30), d(32)), false));
        check("booking inside the maintenance period rejected (maintenance message)", attempt(() -> book(custA, V_MAINT, d(31), d(33))).contains("maintenance"));
        check("booking starting on the last maintenance day rejected", refused(() -> book(custA, V_MAINT, d(32), d(34))));
        check("booking returning on the first maintenance day accepted", book(custA, V_MAINT, d(28), d(30)) > 0);
        check("booking after the maintenance period accepted", book(custA, V_MAINT, d(33), d(35)) > 0);
        check("availability list agrees (blocked inside, free outside)", !bookable(V_MAINT, d(31), d(32)) && bookable(V_MAINT, d(40), d(42)));

        int scheduled = lastJobId(V_MAINT);
        check("a Scheduled job cannot be completed before it is started", attempt(() -> { md.completeLog(scheduled, TODAY.toString()); return null; }).contains("start it first"));
        check("a job starting in the future cannot be started early", refused(() -> { md.startLog(scheduled); return null; }));
        check("'start now' with a future start date is refused", refused(() -> md.addLog(job(V_MAINT, d(3), null), true)));

        // In Progress job: status Maintenance, bookings blocked, completion releases the vehicle
        check("job started now (open-ended) accepted", md.addLog(job(V_LATE, TODAY, null), true));
        check("vehicle is 'Maintenance' while the job is In Progress", "Maintenance".equals(vStatus(V_LATE)));
        check("booking today refused during active maintenance", refused(() -> book(custA, V_LATE, d(0), d(2))));
        check("booking far in the future refused while the job is open-ended", refused(() -> book(custA, V_LATE, d(200), d(202))));
        int jobId = lastJobId(V_LATE);
        List<Integer> overrun = md.completeLog(jobId, TODAY.toString());
        check("completing reports no booking conflict", overrun.isEmpty());
        check("vehicle is 'Available' again after completion", "Available".equals(vStatus(V_LATE)));
        check("a completed job cannot be completed again", refused(() -> { md.completeLog(jobId, TODAY.toString()); return null; }));
        check("booking accepted after maintenance completed", book(custA, V_LATE, d(1), d(2)) > 0);

        check("a vehicle that is out on rent cannot be started on maintenance", refused(() -> md.addLog(job(V_RENT, TODAY, null), true)));
        check("customers cannot touch maintenance", refusedAs(userA, "CUSTOMER", () -> md.addLog(job(V_MAINT, d(60), d(61)), false)));
        as(staffUser, "STAFF");
        // deleting an In Progress job frees the vehicle
        md.addLog(job(V_AVAIL, TODAY, d(1)), true);
        check("vehicle in maintenance while job runs", "Maintenance".equals(vStatus(V_AVAIL)));
        md.deleteLog(lastJobId(V_AVAIL));
        check("deleting the In Progress job frees the vehicle", "Available".equals(vStatus(V_AVAIL)));
    }
    static boolean refusedAs(int uid, String role, Callable<?> c) { as(uid, role); return refused(c); }

    // 5 ───────────────────────────────────────────────────────
    static void t5_cancel() throws Exception {
        System.out.println("[5. Cancel a booking]");
        as(userA, "CUSTOMER");
        int id = book(custA, V_AVAIL, d(70), d(73));
        check("3 nights reserved before cancelling", scalar("SELECT COUNT(*) FROM booking_days WHERE booking_id = ?", id).equals("3"));
        check("same dates refused while booked", refused(() -> book(custA, V_AVAIL, d(71), d(72))));
        new BookingDAO().cancelBooking(id);
        check("status Cancelled", "Cancelled".equals(bStatus(id)));
        check("reserved nights released", scalar("SELECT COUNT(*) FROM booking_days WHERE booking_id = ?", id).equals("0"));
        check("balance_due set to 0", Double.parseDouble(scalar("SELECT balance_due FROM bookings WHERE booking_id = ?", id)) == 0.0);
        check("the same dates can be booked again", book(custA, V_AVAIL, d(70), d(73)) > 0);
        check("vehicle status unchanged ('Available')", "Available".equals(vStatus(V_AVAIL)));
        check("a cancelled booking cannot be cancelled twice", refused(() -> { new BookingDAO().cancelBooking(id); return null; }));
        as(staffUser, "STAFF");
        int picked = book(custA, V_LATE, d(0), d(1)); new BookingDAO().confirmPickup(picked);
        check("a picked-up booking cannot be cancelled", refused(() -> { new BookingDAO().cancelBooking(picked); return null; }));
        new BookingDAO().completeBookingWithFine(picked, TODAY.toString());
    }

    // 6 ───────────────────────────────────────────────────────
    static void t6_complete() throws Exception {
        System.out.println("[6. Complete a booking]");
        as(staffUser, "STAFF");
        int rentedBooking = Integer.parseInt(scalar("SELECT booking_id FROM bookings WHERE vehicle_id = ? AND pickup_at IS NOT NULL AND status = 'Confirmed'", V_RENT));
        int futureNights = Integer.parseInt(scalar("SELECT COUNT(*) FROM booking_days WHERE vehicle_id = ? AND booking_id <> ?", V_RENT, rentedBooking));
        new BookingDAO().completeBookingWithFine(rentedBooking, TODAY.toString());
        check("status Completed", "Completed".equals(bStatus(rentedBooking)));
        check("vehicle back to 'Available'", "Available".equals(vStatus(V_RENT)));
        check("its nights are released", scalar("SELECT COUNT(*) FROM booking_days WHERE booking_id = ?", rentedBooking).equals("0"));
        check("the customer's later booking keeps its reservation", nights(V_RENT) == futureNights && futureNights == 2);
        check("a Completed booking cannot be completed again", refused(() -> { new BookingDAO().completeBookingWithFine(rentedBooking, TODAY.toString()); return null; }));
        check("completing with a future return date is refused", refused(() -> {
            int b = book(custA, V_LATE, d(5), d(6)); new BookingDAO().completeBookingWithFine(b, d(3).toString()); return null; }));

        // late fine: move a booking into the past with SQL (the app itself never creates past bookings)
        int late = book(custA, V_LATE, d(20), d(23));
        exec("UPDATE bookings SET from_date = ?, to_date = ? WHERE booking_id = ?", java.sql.Date.valueOf(d(-6)), java.sql.Date.valueOf(d(-3)), late);
        exec("UPDATE booking_days SET night_date = DATE_SUB(night_date, INTERVAL 26 DAY) WHERE booking_id = ?", late);
        new BookingDAO().completeBookingWithFine(late, TODAY.toString());
        check("3 days late -> extra_days = 3, late_fine = 1500", scalar("SELECT extra_days FROM bookings WHERE booking_id = ?", late).equals("3")
                && Double.parseDouble(scalar("SELECT late_fine FROM bookings WHERE booking_id = ?", late)) == 1500.0);
        check("balance_due = rent + fine - verified payments",
              Math.abs(Double.parseDouble(scalar("SELECT balance_due FROM bookings WHERE booking_id = ?", late))
                     - Double.parseDouble(scalar("SELECT total_rent + late_fine - COALESCE((SELECT SUM(amount) FROM payments WHERE booking_id = ? AND is_verified = TRUE),0) FROM bookings WHERE booking_id = ?", late, late))) < 0.01);
        check("completion without pick-up does not change the vehicle's status", "Available".equals(vStatus(V_LATE)));
    }

    // 7 ───────────────────────────────────────────────────────
    static void t7_concurrent() throws Exception {
        System.out.println("[7. Concurrent booking attempts]  (staff session shared by all threads; each thread has its own DB connection)");
        as(staffUser, "STAFF");

        // 7a: 8 threads, identical dates -> exactly one winner
        int n = 8;
        LocalDate f = d(100), t = d(103);
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch ready = new CountDownLatch(n), go = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger(), vrms = new AtomicInteger(), other = new AtomicInteger();
        List<Future<?>> fs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            final int cust = (i % 2 == 0) ? custA : custB;
            fs.add(pool.submit(() -> {
                ready.countDown();
                try { go.await(); book(cust, V_CONC, f, t); ok.incrementAndGet(); }
                catch (VRMSException e) { vrms.incrementAndGet(); }
                catch (Exception e) { other.incrementAndGet(); System.out.println("    unexpected: " + e); }
            }));
        }
        ready.await(); go.countDown();
        for (Future<?> x : fs) x.get(60, TimeUnit.SECONDS);
        pool.shutdown();
        check("8 simultaneous identical bookings: exactly ONE succeeded (ok=" + ok + ")", ok.get() == 1);
        check("the other 7 were refused with a clear business message (not a crash) (vrms=" + vrms + ", other=" + other + ")", vrms.get() == 7 && other.get() == 0);
        check("database holds exactly one active booking and 3 reserved nights", activeBookings(V_CONC) == 1 && nights(V_CONC) == 3);

        // 7b: 10 threads with shifted overlapping ranges -> whatever wins must never share a night
        int m = 10;
        ExecutorService pool2 = Executors.newFixedThreadPool(m);
        CountDownLatch ready2 = new CountDownLatch(m), go2 = new CountDownLatch(1);
        AtomicInteger ok2 = new AtomicInteger(), bad2 = new AtomicInteger();
        List<Future<?>> fs2 = new ArrayList<>();
        for (int i = 0; i < m; i++) {
            final int shift = i;
            fs2.add(pool2.submit(() -> {
                ready2.countDown();
                try { go2.await(); book(custB, V_CONC, d(110 + shift), d(114 + shift)); ok2.incrementAndGet(); }
                catch (VRMSException e) { /* expected for losers */ }
                catch (Exception e) { bad2.incrementAndGet(); System.out.println("    unexpected: " + e); }
            }));
        }
        ready2.await(); go2.countDown();
        for (Future<?> x : fs2) x.get(60, TimeUnit.SECONDS);
        pool2.shutdown();
        check("overlapping ranges: at least one succeeded and no unexpected errors (ok=" + ok2 + ")", ok2.get() >= 1 && bad2.get() == 0);
        String doubleBooked = scalar("SELECT COUNT(*) FROM (SELECT night_date FROM booking_days WHERE vehicle_id = ? GROUP BY night_date HAVING COUNT(*) > 1) x", V_CONC);
        check("no night is reserved twice", "0".equals(doubleBooked));
        String overlapping = scalar("SELECT COUNT(*) FROM bookings a JOIN bookings b ON a.vehicle_id = b.vehicle_id AND a.booking_id < b.booking_id " +
                "AND a.from_date < b.to_date AND a.to_date > b.from_date WHERE a.vehicle_id = ? AND a.status IN ('Pending','Confirmed') AND b.status IN ('Pending','Confirmed')", V_CONC);
        check("no two active bookings of the vehicle overlap", "0".equals(overlapping));
        check("reserved nights = 4 x accepted bookings + the 3 of test 7a", nights(V_CONC) == 3 + 4 * ok2.get());
    }

    // 8 ───────────────────────────────────────────────────────
    static void t8_availabilityAfterChanges() throws Exception {
        System.out.println("[8. Availability after booking / maintenance changes]");
        as(staffUser, "STAFF");
        String v = V_AVAIL; LocalDate f = d(150), t = d(152);
        check("free at the start", bookable(v, f, t));
        int id = book(custA, v, f, t);
        check("not bookable for the booked dates after booking", !bookable(v, f, t));
        check("still bookable for other dates", bookable(v, d(160), d(162)));
        new BookingDAO().cancelBooking(id);
        check("bookable again after cancel", bookable(v, f, t));
        MaintenanceDAO md = new MaintenanceDAO();
        md.addLog(job(v, f, t), false);
        check("not bookable during scheduled maintenance", !bookable(v, f, t));
        md.deleteLog(lastJobId(v));
        check("bookable again after the maintenance job is removed", bookable(v, f, t));
        check("checkAvailability (used by the booking dialogs) agrees: free now, blocked while booked",
              new VehicleDAO().checkAvailability(v, f, t) == null && book(custB, v, f, t) > 0 && new VehicleDAO().checkAvailability(v, f, t) != null);
    }
}
