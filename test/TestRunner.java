import com.vrms.dao.*;
import com.vrms.database.DBConnection;
import com.vrms.model.*;
import com.vrms.util.*;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.*;

/**
 * Self-contained test runner (no JUnit needed):  see README "Running the tests".
 * These tests need NO database: they cover pure logic, input validation, configuration handling and the
 * permission checks that run before any SQL is executed. Database-backed behaviour is NOT covered here.
 */
public class TestRunner {

    static int passed = 0, failed = 0;

    static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("  PASS  " + name); }
        else    { failed++; System.out.println("  FAIL  " + name); }
    }

    interface Thrower { void run() throws Exception; }

    static <T extends Throwable> boolean throwsType(Class<T> type, Thrower t) {
        try { t.run(); return false; }
        catch (Throwable e) { return type.isInstance(e); }
    }

    static String messageOf(Thrower t) {
        try { t.run(); return ""; } catch (Throwable e) { return String.valueOf(e.getMessage()); }
    }

    static void loginAs(String role) {
        SessionManager.logout();
        User u = new User();
        u.setId(99); u.setUsername("test_" + role.toLowerCase()); u.setRole(role); u.setFullName("Test " + role);
        u.setEmail("t@example.com"); u.setActive(true);
        SessionManager.login(u);
    }

    public static void main(String[] args) throws Exception {
        passwordTests();
        pricingTests();
        validatorTests();
        configTests();
        throttleTests();
        authorizationTests();
        preDatabaseValidationTests();
        billTests();
        upiTests();
        availabilityRuleTests();
        statusRuleTests();
        scenarioModelTests();
        staticSourceChecks();
        System.out.println("\n" + passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    // ───────────────────────────────────────────────────────────
    static void passwordTests() throws Exception {
        System.out.println("[Password hashing - BCrypt]");
        char[] pw = "Sample#Pass1".toCharArray();
        String h1 = PasswordUtil.hash(pw), h2 = PasswordUtil.hash(pw);
        check("hash has BCrypt format $2y$10$ + 53 chars", h1.matches("^\\$2y\\$10\\$.{53}$"));
        check("hash does not contain the plain password", !h1.contains("Sample"));
        check("two hashes of the same password differ (random salt)", !h1.equals(h2));
        check("correct password verifies", PasswordUtil.verify(pw, h1));
        check("wrong password is rejected", !PasswordUtil.verify("Sample#Pass2".toCharArray(), h1));
        check("empty password is rejected", !PasswordUtil.verify(new char[0], h1));
        check("malformed hash is rejected (no exception)", !PasswordUtil.verify(pw, "not-a-hash"));
        check("legacy plain-text value in DB can never log in", !PasswordUtil.verify("admin123".toCharArray(), "admin123"));
        check("null inputs handled", !PasswordUtil.verify(null, h1) && !PasswordUtil.verify(pw, null));
        // hash produced by an independent implementation (glibc crypt, generated with python's crypt module)
        String libc = "$2b$10$MywA3haLYleYkHRE5vTCXeOz2yr7OiLvQ.jMm3YltGu0eE2dWXZlK";   // created by glibc crypt() for the password Libc#Test1
        check("hash made by an independent implementation (glibc, $2b$) verifies in Java", PasswordUtil.verify("Libc#Test1".toCharArray(), libc));
        check("...and rejects a wrong password", !PasswordUtil.verify("Libc#Test2".toCharArray(), libc));

        check("policy: < 8 chars rejected", throwsType(VRMSException.class, () -> PasswordUtil.validateNewPassword("Ab1".toCharArray())));
        check("policy: letters only rejected", throwsType(VRMSException.class, () -> PasswordUtil.validateNewPassword("abcdefghij".toCharArray())));
        check("policy: digits only rejected", throwsType(VRMSException.class, () -> PasswordUtil.validateNewPassword("1234567890".toCharArray())));
        check("policy: > 72 bytes rejected", throwsType(VRMSException.class, () -> PasswordUtil.validateNewPassword(("a1" + "x".repeat(80)).toCharArray())));
        check("policy: good password accepted", noThrow(() -> PasswordUtil.validateNewPassword("Good-pass-9".toCharArray())));

        // The demo hashes shipped in sql/vrms_database.sql must match the documented demo passwords
        String sql = new String(Files.readAllBytes(Paths.get("sql/vrms_database.sql")));
        Map<String, String> demo = new LinkedHashMap<>();
        demo.put("admin", "Admin@123"); demo.put("staff1", "Staff@123"); demo.put("staff2", "Staff@123");
        demo.put("customer1", "Cust@1234"); demo.put("customer2", "Cust@1234");
        Matcher m = Pattern.compile("\\('(\\w+)',\\s*'(\\$2y\\$10\\$[^']+)'").matcher(sql);
        int found = 0;
        while (m.find()) {
            found++;
            check("SQL seed hash for '" + m.group(1) + "' verifies with its demo password",
                    PasswordUtil.verify(demo.get(m.group(1)).toCharArray(), m.group(2)));
        }
        check("SQL script seeds exactly 5 demo users with hashes", found == 5);
        check("SQL script contains no plain-text demo passwords", !sql.contains("admin123") && !sql.contains("staff123") && !sql.contains("cust123"));
    }

    static boolean noThrow(Thrower t) { try { t.run(); return true; } catch (Throwable e) { return false; } }

    // ───────────────────────────────────────────────────────────
    static void pricingTests() {
        System.out.println("[Pricing rules]");
        PricingEngine.PriceResult a = PricingEngine.calculate(1500, 3, "2026-12-21");   // Mon-Wed
        check("weekday rental: 3 x 1500 = 4500", eq(a.totalRent, 4500) && a.weekendSurcharge == 0 && a.discountAmount == 0);
        PricingEngine.PriceResult b = PricingEngine.calculate(1500, 3, "2026-12-18");   // Fri, Sat, Sun
        check("weekend surcharge: Fri-Sun adds 2 x 200", eq(b.weekendSurcharge, 400) && eq(b.totalRent, 4900));
        PricingEngine.PriceResult c = PricingEngine.calculate(1000, 5, "2026-12-21");
        check("exactly 5 days: no long-rental discount", c.discountAmount == 0);
        PricingEngine.PriceResult d = PricingEngine.calculate(1000, 6, "2026-12-21");   // Mon-Sat: 1 weekend day
        check("6 days: 10% discount on base, +200 weekend => 6000+200-600 = 5600", eq(d.discountAmount, 600) && eq(d.totalRent, 5600));
        PricingEngine.PriceResult e = PricingEngine.calculate(333.33, 7, "2026-12-21"); // Mon-Sun: 2 weekend days
        check("amounts rounded to 2 decimals and add up (2499.98)", eq(e.baseRent, 2333.31) && eq(e.discountAmount, 233.33) && eq(e.totalRent, 2499.98));
        PricingEngine.LateFineResult l1 = PricingEngine.calculateLateFine("2026-12-20", "2026-12-23", 1000);
        check("late fine: 3 days late = 3 x 500 = 1500", l1.isLate && l1.extraDays == 3 && eq(l1.totalFine, 1500));
        PricingEngine.LateFineResult l2 = PricingEngine.calculateLateFine("2026-12-20", "2026-12-20", 1000);
        check("late fine: on time = 0", !l2.isLate && l2.totalFine == 0);
        PricingEngine.LateFineResult l3 = PricingEngine.calculateLateFine("2026-12-20", "2026-12-18", 1000);
        check("late fine: early return = 0", !l3.isLate && l3.totalFine == 0);
    }

    static boolean eq(double a, double b) { return Math.abs(a - b) < 0.005; }

    // ───────────────────────────────────────────────────────────
    static void validatorTests() {
        System.out.println("[Input validation]");
        check("phone: 10 digits ok", noThrow(() -> Validator.phone("9000000001")));
        check("phone: letters rejected", throwsType(VRMSException.class, () -> Validator.phone("90000000AB")));
        check("phone: 9 digits rejected", throwsType(VRMSException.class, () -> Validator.phone("900000000")));
        check("email: valid ok", noThrow(() -> Validator.email("a.b@example.com")));
        check("email: invalid rejected", throwsType(VRMSException.class, () -> Validator.email("a@b")));
        check("username: allowed chars ok", noThrow(() -> Validator.username("john_doe-1")));
        check("username: quote/space/semicolon rejected", throwsType(VRMSException.class, () -> Validator.username("x' OR 1=1;--")));
        check("licence: SQL-ish text rejected", throwsType(VRMSException.class, () -> Validator.licenseNo("A'; DROP TABLE users;--")));
        check("vehicle id: valid ok / bad rejected", noThrow(() -> Validator.vehicleId("V011")) && throwsType(VRMSException.class, () -> Validator.vehicleId("V 1;")));
        check("date: valid parses", noThrow(() -> Validator.date("2026-12-31", "d")));
        check("date: 2026-02-30 rejected", throwsType(VRMSException.class, () -> Validator.date("2026-02-30", "d")));
        check("date: wrong format rejected", throwsType(VRMSException.class, () -> Validator.date("31/12/2026", "d")));
        check("amount: 1500.50 parses", noThrow(() -> { if (Validator.parseAmount("1500.50", "a") != 1500.50) throw new Exception(); }));
        check("amount: '1e5' / '-5' / 'abc' / 3 decimals rejected",
                throwsType(VRMSException.class, () -> Validator.parseAmount("1e5", "a")) &&
                throwsType(VRMSException.class, () -> Validator.parseAmount("-5", "a")) &&
                throwsType(VRMSException.class, () -> Validator.parseAmount("abc", "a")) &&
                throwsType(VRMSException.class, () -> Validator.parseAmount("1.234", "a")));
        check("positiveAmount rejects 0, NaN", throwsType(VRMSException.class, () -> Validator.positiveAmount(0, "a")) && throwsType(VRMSException.class, () -> Validator.positiveAmount(Double.NaN, "a")));
        Method like = null;
        try {
            Class<?> ds = Class.forName("com.vrms.dao.DaoSupport");
            like = ds.getDeclaredMethod("likePattern", String.class); like.setAccessible(true);
            check("LIKE search escapes % and _ and backslash", "%a\\%b\\_c\\\\d%".equals(like.invoke(null, "a%b_c\\d")));
        } catch (Exception ex) { check("LIKE escaping test could run: " + ex, false); }
    }

    // ───────────────────────────────────────────────────────────
    static void configTests() throws Exception {
        System.out.println("[Database configuration]");
        Class<?> cfg = Class.forName("com.vrms.database.DBConfig");
        Method from = cfg.getDeclaredMethod("from", Map.class, Properties.class, String.class);
        from.setAccessible(true);

        Properties empty = new Properties();
        String msg = invokeMsg(from, new HashMap<String, String>(), empty, "x");
        check("missing config -> clear error naming db.url/db.user", msg.contains("not configured") && msg.contains("db.url") && msg.contains("db.user"));

        Properties file = new Properties();
        file.setProperty("db.url", "jdbc:mysql://localhost:3306/vrms_db"); file.setProperty("db.user", "fileuser"); file.setProperty("db.password", "filepw");
        Object ok = from.invoke(null, new HashMap<String, String>(), file, "x");
        check("values are read from the properties file", "fileuser".equals(call(ok, "user")) && "filepw".equals(call(ok, "password")));

        Map<String, String> env = new HashMap<>();
        env.put("VRMS_DB_USER", "envuser"); env.put("VRMS_DB_PASSWORD", "envpw");
        Object o2 = from.invoke(null, env, file, "x");
        check("environment variables override the file", "envuser".equals(call(o2, "user")) && "envpw".equals(call(o2, "password")));

        Properties nopw = new Properties(); nopw.setProperty("db.url", "jdbc:mysql://h/db"); nopw.setProperty("db.user", "u");
        Object o3 = from.invoke(null, new HashMap<String, String>(), nopw, "x");
        check("empty password is allowed (local XAMPP style)", "".equals(call(o3, "password")));

        Properties bad = new Properties(); bad.setProperty("db.url", "jdbc:postgresql://h/db"); bad.setProperty("db.user", "u");
        check("non-MySQL URL rejected", invokeMsg(from, new HashMap<String, String>(), bad, "x").contains("jdbc:mysql"));

        // With no config in the working dir and no env vars, DBConnection must fail cleanly (not NPE / not connect)
        String problem = DBConnection.checkConnection();
        boolean envSet = System.getenv("VRMS_DB_URL") != null;
        check("DBConnection without configuration reports a helpful message", envSet || (problem != null && problem.contains("not configured")));
        check("error message never contains a password value", !msg.contains("filepw") && (problem == null || !problem.contains("filepw")));
    }

    static String invokeMsg(Method m, Object... a) throws Exception {
        try { m.invoke(null, a); return ""; }
        catch (java.lang.reflect.InvocationTargetException e) { return String.valueOf(e.getCause().getMessage()); }
    }
    static Object call(Object o, String method) throws Exception { Method m = o.getClass().getDeclaredMethod(method); m.setAccessible(true); return m.invoke(o); }

    // ───────────────────────────────────────────────────────────
    static void throttleTests() throws Exception {
        System.out.println("[Login throttle]");
        Class<?> t = Class.forName("com.vrms.util.LoginThrottle");
        Method reset = t.getDeclaredMethod("reset"); reset.setAccessible(true); reset.invoke(null);
        check("not locked initially", LoginThrottle.secondsLocked("bob") == 0);
        for (int i = 0; i < 4; i++) LoginThrottle.recordFailure("bob");
        check("not locked after 4 failures", LoginThrottle.secondsLocked("bob") == 0);
        LoginThrottle.recordFailure("bob");
        check("locked after 5 failures", LoginThrottle.secondsLocked("BOB") > 0);
        check("other users unaffected", LoginThrottle.secondsLocked("alice") == 0);
        LoginThrottle.recordSuccess("bob");
        check("success clears the lock", LoginThrottle.secondsLocked("bob") == 0);
        reset.invoke(null);
        for (int i = 0; i < 5; i++) LoginThrottle.recordFailure("carol");
        check("UserDAO.login refuses while locked (before touching the database)",
                throwsType(AccessDeniedException.class, () -> new UserDAO().login("carol", "whatever1".toCharArray())));
        reset.invoke(null);
    }

    // ───────────────────────────────────────────────────────────
    static void authorizationTests() {
        System.out.println("[Authorization enforced in the DAO layer - no database needed]");
        BookingDAO bd = new BookingDAO(); CustomerDAO cd = new CustomerDAO(); UserDAO ud = new UserDAO();
        PaymentDAO pd = new PaymentDAO(); MaintenanceDAO md = new MaintenanceDAO(); VehicleDAO vd = new VehicleDAO();

        SessionManager.logout();
        check("not logged in: cannot list vehicles", throwsType(AccessDeniedException.class, vd::getAllVehicles));
        check("not logged in: cannot read bookings of a customer", throwsType(AccessDeniedException.class, () -> bd.getBookingsByCustomer(1)));

        loginAs("CUSTOMER");
        check("CUSTOMER cannot list all bookings", throwsType(AccessDeniedException.class, bd::getAllBookingsWithDetails));
        check("CUSTOMER cannot list bookings by status", throwsType(AccessDeniedException.class, () -> bd.getBookingsByStatus("Confirmed")));
        check("CUSTOMER cannot list all customers", throwsType(AccessDeniedException.class, cd::getAllCustomers));
        check("CUSTOMER cannot search customers", throwsType(AccessDeniedException.class, () -> cd.searchCustomers("a")));
        check("CUSTOMER cannot list users", throwsType(AccessDeniedException.class, ud::getAllUsers));
        check("CUSTOMER cannot create users", throwsType(AccessDeniedException.class, () -> ud.createUser(new User(), "Passw0rd!x".toCharArray())));
        check("CUSTOMER cannot read all payments", throwsType(AccessDeniedException.class, pd::getAllPayments));
        check("CUSTOMER cannot record payments", throwsType(AccessDeniedException.class, () -> pd.addPayment(new Payment())));
        check("CUSTOMER cannot verify payments", throwsType(AccessDeniedException.class, () -> pd.verifyPayment(1)));
        check("CUSTOMER cannot read maintenance logs", throwsType(AccessDeniedException.class, md::getAllLogs));
        check("CUSTOMER cannot add/edit/delete vehicles", throwsType(AccessDeniedException.class, () -> vd.addVehicle(new Vehicle()))
                && throwsType(AccessDeniedException.class, () -> vd.updateVehicle(new Vehicle()))
                && throwsType(AccessDeniedException.class, () -> vd.deleteVehicle("V001")));
        check("CUSTOMER cannot delete customers", throwsType(AccessDeniedException.class, () -> cd.deleteCustomer(1)));
        check("CUSTOMER cannot complete bookings / confirm pickup", throwsType(AccessDeniedException.class, () -> bd.completeBookingWithFine(1, "2026-12-18"))
                && throwsType(AccessDeniedException.class, () -> bd.confirmPickup(1)));
        check("CUSTOMER cannot read statistics", throwsType(AccessDeniedException.class, bd::getTotalRevenue)
                && throwsType(AccessDeniedException.class, () -> bd.getRevenueReport("2026-01-01", "2026-12-31")));
        check("CUSTOMER cannot create a profile for ANOTHER user id", throwsType(AccessDeniedException.class, () -> cd.addCustomerWithUserId(validCustomer(), 12345)));
        check("CUSTOMER cannot look up another user's customer profile", throwsType(AccessDeniedException.class, () -> cd.getCustomerByUserId(12345)));

        loginAs("STAFF");
        check("STAFF cannot list users or create users", throwsType(AccessDeniedException.class, ud::getAllUsers) && throwsType(AccessDeniedException.class, () -> ud.createUser(new User(), "Passw0rd!x".toCharArray())));
        check("STAFF cannot add/delete vehicles", throwsType(AccessDeniedException.class, () -> vd.addVehicle(new Vehicle())) && throwsType(AccessDeniedException.class, () -> vd.deleteVehicle("V001")));
        check("STAFF cannot add/edit/delete customers", throwsType(AccessDeniedException.class, () -> cd.addCustomer(validCustomer()))
                && throwsType(AccessDeniedException.class, () -> cd.updateCustomer(validCustomer()))
                && throwsType(AccessDeniedException.class, () -> cd.deleteCustomer(1)));
        check("STAFF cannot reset other users' passwords", throwsType(AccessDeniedException.class, () -> ud.adminResetPassword(1, "Passw0rd!x".toCharArray())));

        loginAs("ADMIN");
        check("ADMIN does not create bookings (staff/customer only)", throwsType(AccessDeniedException.class, () -> bd.createBooking(new Booking(), "Cash", "t")));
        SessionManager.logout();
    }

    static Customer validCustomer() {
        Customer c = new Customer();
        c.setFullName("Demo Person"); c.setEmail("demo.person@example.com"); c.setPhone("9000000009");
        c.setLicenseNo("DEMO-LIC-9999"); c.setAddress("Sample"); c.setIdProofType("PAN"); c.setIdProofNo("DEMO");
        return c;
    }

    // ───────────────────────────────────────────────────────────
    static void preDatabaseValidationTests() {
        System.out.println("[Server-side validation runs before any SQL]");
        loginAs("STAFF");
        BookingDAO bd = new BookingDAO();
        java.time.LocalDate today = java.time.LocalDate.now();
        Booking b = new Booking(); b.setCustomerId(1); b.setVehicleId("V001");
        b.setFromDate(today.minusDays(1).toString()); b.setToDate(today.plusDays(2).toString()); b.setAdvancePaid(100);
        check("booking in the past rejected", messageOf(() -> bd.createBooking(b, "Cash", "t")).contains("past"));
        b.setFromDate(today.plusDays(5).toString()); b.setToDate(today.plusDays(3).toString());
        check("return date before pickup rejected", messageOf(() -> bd.createBooking(b, "Cash", "t")).contains("after the pickup"));
        b.setToDate(today.plusDays(5).toString());
        check("same-day (0 day) rental rejected", messageOf(() -> bd.createBooking(b, "Cash", "t")).contains("after the pickup"));
        b.setToDate(today.plusDays(400).toString());
        check("rental longer than 365 days rejected", throwsType(VRMSException.class, () -> bd.createBooking(b, "Cash", "t")));
        b.setToDate(today.plusDays(7).toString()); b.setAdvancePaid(-5);
        check("negative advance rejected", throwsType(VRMSException.class, () -> bd.createBooking(b, "Cash", "t")));
        b.setAdvancePaid(100);
        check("unknown payment mode rejected", throwsType(VRMSException.class, () -> bd.createBooking(b, "Bitcoin", "t")));
        b.setFromDate("2026-13-45");
        check("invalid date text rejected", throwsType(VRMSException.class, () -> bd.createBooking(b, "Cash", "t")));
        check("completing with a FUTURE return date rejected", throwsType(VRMSException.class, () -> bd.completeBookingWithFine(1, today.plusDays(2).toString())));
        check("completing with a malformed date rejected", throwsType(VRMSException.class, () -> bd.completeBookingWithFine(1, "yesterday")));
        check("revenue report with To < From rejected", throwsType(VRMSException.class, () -> bd.getRevenueReport("2026-12-31", "2026-01-01")));

        PaymentDAO pd = new PaymentDAO();
        Payment p = new Payment(); p.setBookingId(1); p.setAmount(-10); p.setPaymentMode("Cash");
        check("negative payment rejected", throwsType(VRMSException.class, () -> pd.addPayment(p)));
        p.setAmount(0);
        check("zero payment rejected", throwsType(VRMSException.class, () -> pd.addPayment(p)));
        p.setAmount(100); p.setPaymentMode("Cheque");
        check("unknown payment mode rejected", throwsType(VRMSException.class, () -> pd.addPayment(p)));

        MaintenanceDAO md = new MaintenanceDAO();
        MaintenanceLog log = new MaintenanceLog(); log.setVehicleId("V001"); log.setMaintenanceType(" "); log.setStartDate(today.toString());
        check("maintenance without a type rejected", throwsType(VRMSException.class, () -> md.addLog(log, false)));
        log.setMaintenanceType("Oil Change"); log.setStartDate("nope");
        check("maintenance with bad start date rejected", throwsType(VRMSException.class, () -> md.addLog(log, false)));
        log.setStartDate(today.toString()); log.setCost(-1);
        check("negative maintenance cost rejected", throwsType(VRMSException.class, () -> md.addLog(log, false)));
        check("maintenance completion in the future rejected", throwsType(VRMSException.class, () -> md.completeLog(1, today.plusDays(3).toString())));

        UserDAO ud = new UserDAO();
        User u = new User(); u.setUsername("new_user"); u.setFullName("New User"); u.setEmail("n@example.com");
        Customer cust = validCustomer();
        check("registration: weak password rejected", throwsType(VRMSException.class, () -> ud.registerCustomer(u, "short1".toCharArray(), cust)));
        check("registration: password without digit rejected", throwsType(VRMSException.class, () -> ud.registerCustomer(u, "onlyletters".toCharArray(), cust)));
        u.setUsername("bad name;--");
        check("registration: SQL-ish username rejected", throwsType(VRMSException.class, () -> ud.registerCustomer(u, "Good-pass-9".toCharArray(), cust)));
        u.setUsername("new_user"); cust.setPhone("12345");
        check("registration: bad phone rejected", throwsType(VRMSException.class, () -> ud.registerCustomer(u, "Good-pass-9".toCharArray(), cust)));

        loginAs("ADMIN");
        Vehicle v = new Vehicle(); v.setVehicleId("V 1;"); v.setVehicleName("x"); v.setVehicleType("Car"); v.setBrand("b"); v.setModel("m"); v.setYear(2020); v.setRentPerDay(100); v.setFuelType("Petrol"); v.setSeats(4);
        check("vehicle: invalid id rejected", throwsType(VRMSException.class, () -> new VehicleDAO().addVehicle(v)));
        v.setVehicleId("V099"); v.setRentPerDay(0);
        check("vehicle: zero rent rejected", throwsType(VRMSException.class, () -> new VehicleDAO().addVehicle(v)));
        v.setRentPerDay(100); v.setYear(1900);
        check("vehicle: year 1900 rejected", throwsType(VRMSException.class, () -> new VehicleDAO().addVehicle(v)));
        v.setYear(2020); v.setVehicleType("Spaceship");
        check("vehicle: unknown type rejected", throwsType(VRMSException.class, () -> new VehicleDAO().addVehicle(v)));
        User admin = new User(); admin.setUsername("ab"); admin.setFullName("A"); admin.setEmail("a@example.com"); admin.setRole("ADMIN");
        check("admin create user: username too short rejected", throwsType(VRMSException.class, () -> new UserDAO().createUser(admin, "Good-pass-9".toCharArray())));
        SessionManager.logout();
    }

    // ───────────────────────────────────────────────────────────
    static void billTests() {
        System.out.println("[Bill generation]");
        Booking b = new Booking();
        b.setBookingId(7); b.setStatus("Confirmed"); b.setFromDate("2026-12-21"); b.setToDate("2026-12-24"); b.setNumDays(3);
        b.setBaseRent(4500); b.setTotalRent(4500); b.setAdvancePaid(1500); b.setPaidTotal(0); b.setDeclaredTotal(1500); b.setBookingDate("2026-12-18 10:00:00");
        Customer c = validCustomer(); Vehicle v = new Vehicle();
        v.setVehicleId("V002"); v.setVehicleName("Honda City"); v.setVehicleType("Car"); v.setBrand("Honda"); v.setModel("City"); v.setYear(2021); v.setFuelType("Petrol"); v.setRentPerDay(1500);
        String bill = BillGenerator.generateBill(b, c, v);
        check("unverified advance is NOT counted as paid (balance = full 4500)", bill.contains("Balance Due   : ₹4500.00"));
        check("bill shows the amount awaiting verification", bill.contains("Awaiting verification: ₹1500.00"));
        b.setPaidTotal(1500);
        String bill2 = BillGenerator.generateBill(b, c, v);
        check("after verification balance = 3000", bill2.contains("Balance Due   : ₹3000.00") && !bill2.contains("Awaiting verification"));
        b.setLateFine(1000); b.setExtraDays(2); b.setStatus("Completed");
        check("late fine is added to the balance (4500+1000-1500 = 4000)", BillGenerator.generateBill(b, c, v).contains("Balance Due   : ₹4000.00"));
        b.setStatus("Cancelled");
        check("cancelled booking shows balance 0", BillGenerator.generateBill(b, c, v).contains("Balance Due   : ₹0.00"));
        check("bill is marked as demo output", bill.contains("DEMO"));
    }

    // ───────────────────────────────────────────────────────────
    static void upiTests() throws Exception {
        System.out.println("[UPI demo dialog]");
        Class<?> d = Class.forName("com.vrms.gui.UpiQrDialog");
        Method m = d.getDeclaredMethod("buildUpiLink", String.class, String.class, double.class, String.class);
        m.setAccessible(true);
        String link = (String) m.invoke(null, "demo.rental@example", "VRMS Demo Rentals", 1500.5, "Advance for Honda City");
        check("UPI link is a standard upi://pay URI with encoded fields",
                link.equals("upi://pay?pa=demo.rental%40example&pn=VRMS%20Demo%20Rentals&am=1500.50&cu=INR&tn=Advance%20for%20Honda%20City"));
        String src = new String(Files.readAllBytes(Paths.get("src/com/vrms/gui/UpiQrDialog.java")));
        check("dialog no longer draws a fake QR pattern", !src.contains("drawFinder") && !src.contains("new java.util.Random"));
    }

    // ───────────────────────────────────────────────────────────
    static LocalDate d(int plusDays) { return LocalDate.now().plusDays(plusDays); }

    static void availabilityRuleTests() {
        System.out.println("[Date-based availability rules (pure logic)]");
        // bookings occupy nights [from, to)
        check("identical ranges overlap", AvailabilityRules.bookingsOverlap(d(10), d(13), d(10), d(13)));
        check("partial overlap (shared night) detected", AvailabilityRules.bookingsOverlap(d(10), d(13), d(12), d(15)));
        check("contained range overlaps", AvailabilityRules.bookingsOverlap(d(10), d(15), d(11), d(12)));
        check("one shared night at the start overlaps", AvailabilityRules.bookingsOverlap(d(10), d(13), d(9), d(11)));
        check("return day == next pick-up day does NOT overlap (same-day turnover)", !AvailabilityRules.bookingsOverlap(d(10), d(13), d(13), d(15)));
        check("...and the other way round", !AvailabilityRules.bookingsOverlap(d(13), d(15), d(10), d(13)));
        check("separated ranges do not overlap", !AvailabilityRules.bookingsOverlap(d(10), d(13), d(20), d(22)));
        check("nights(): 3-day rental has 3 nights, return day excluded", AvailabilityRules.nights(d(10), d(13)).size() == 3
                && AvailabilityRules.nights(d(10), d(13)).get(2).equals(d(12)));

        // maintenance windows [start, end] inclusive
        check("booking inside the maintenance window is blocked", AvailabilityRules.maintenanceBlocks(d(31), d(33), d(30), d(32)));
        check("booking that returns on the day maintenance starts is allowed", !AvailabilityRules.maintenanceBlocks(d(28), d(30), d(30), d(32)));
        check("booking that starts on the LAST maintenance day is blocked", AvailabilityRules.maintenanceBlocks(d(32), d(34), d(30), d(32)));
        check("booking that starts the day after maintenance ends is allowed", !AvailabilityRules.maintenanceBlocks(d(33), d(35), d(30), d(32)));
        check("open-ended maintenance blocks every later booking", AvailabilityRules.maintenanceBlocks(d(400), d(403), d(30), null));
        check("open-ended maintenance does not block bookings that return before it starts", !AvailabilityRules.maintenanceBlocks(d(20), d(30), d(30), null));

        LocalDate today = LocalDate.now();
        check("completed job ends on its real end date", AvailabilityRules.maintenanceEnd("Completed", d(-1), null, today).equals(d(-1)));
        check("open job with future expected end ends then", AvailabilityRules.maintenanceEnd("In Progress", null, d(5), today).equals(d(5)));
        check("open job that overran its expected end still blocks until today", AvailabilityRules.maintenanceEnd("In Progress", null, d(-3), today).equals(today));
        check("open job without expected end is open-ended", AvailabilityRules.maintenanceEnd("Scheduled", null, null, today) == null);

        // the Java overlap rule must be exactly the rule the booking_days primary key enforces (a shared night)
        Random rnd = new Random(42);
        boolean equivalent = true;
        for (int i = 0; i < 20000 && equivalent; i++) {
            int a = rnd.nextInt(30), al = 1 + rnd.nextInt(8), b = rnd.nextInt(30), bl = 1 + rnd.nextInt(8);
            boolean byInterval = AvailabilityRules.bookingsOverlap(d(a), d(a + al), d(b), d(b + bl));
            Set<LocalDate> na = new HashSet<>(AvailabilityRules.nights(d(a), d(a + al)));
            boolean sharesNight = false;
            for (LocalDate n : AvailabilityRules.nights(d(b), d(b + bl))) if (na.contains(n)) { sharesNight = true; break; }
            if (byInterval != sharesNight) equivalent = false;
        }
        check("interval overlap rule == 'shares a night' rule (the booking_days key) for 20,000 random pairs", equivalent);
    }

    static void statusRuleTests() {
        System.out.println("[Maintenance transitions & vehicle status rules (pure logic)]");
        check("Scheduled -> In Progress allowed", StatusRules.canTransition("Scheduled", "In Progress"));
        check("In Progress -> Completed allowed", StatusRules.canTransition("In Progress", "Completed"));
        check("Scheduled -> Completed refused (must be started first)", !StatusRules.canTransition("Scheduled", "Completed"));
        check("Completed is final", !StatusRules.canTransition("Completed", "In Progress") && !StatusRules.canTransition("Completed", "Scheduled"));
        check("no going backwards (In Progress -> Scheduled)", !StatusRules.canTransition("In Progress", "Scheduled"));
        check("same-state and unknown transitions refused", !StatusRules.canTransition("Scheduled", "Scheduled") && !StatusRules.canTransition("Bogus", "Completed") && !StatusRules.canTransition(null, "Completed"));

        check("picked-up booking -> Rented", "Rented".equals(StatusRules.vehicleStatus("Available", false, true, false)));
        check("returned (nothing out) -> Available", "Available".equals(StatusRules.vehicleStatus("Rented", false, false, false)));
        check("job in progress -> Maintenance", "Maintenance".equals(StatusRules.vehicleStatus("Available", true, false, false)));
        check("finishing the only job releases Maintenance -> Available", "Available".equals(StatusRules.vehicleStatus("Maintenance", false, false, true)));
        check("a booking event never releases a manually out-of-service vehicle", "Maintenance".equals(StatusRules.vehicleStatus("Maintenance", false, false, false)));
        check("another job still In Progress keeps Maintenance", "Maintenance".equals(StatusRules.vehicleStatus("Maintenance", true, false, true)));
        check("no change when nothing applies", "Available".equals(StatusRules.vehicleStatus("Available", false, false, false)));
    }

    /** A small in-memory model of one vehicle that applies the SAME pure rules the DAOs use. It is NOT the database. */
    static class VehicleModel {
        String status = "Available";
        final List<AvailabilityRules.BookedRange> bookings = new ArrayList<>();
        final List<AvailabilityRules.MaintenanceWindow> windows = new ArrayList<>();
        final Set<Integer> pickedUp = new HashSet<>();
        final Set<LocalDate> claimedNights = new HashSet<>();     // stands for the booking_days primary key
        int nextId = 1;
        boolean job;

        String conflictFor(LocalDate f, LocalDate t) {
            return AvailabilityRules.conflict("Maintenance".equals(status) && !job, bookings, windows, f, t);
        }
        int book(LocalDate f, LocalDate t) throws VRMSException {
            String why = conflictFor(f, t);
            if (why != null) throw new VRMSException(why);
            for (LocalDate n : AvailabilityRules.nights(f, t)) if (claimedNights.contains(n)) throw new VRMSException("PK violation");
            int id = nextId++;
            bookings.add(new AvailabilityRules.BookedRange(id, f, t));
            claimedNights.addAll(AvailabilityRules.nights(f, t));
            return id;
        }
        private AvailabilityRules.BookedRange find(int id) { for (AvailabilityRules.BookedRange b : bookings) if (b.bookingId == id) return b; return null; }
        void release(int id) { AvailabilityRules.BookedRange b = find(id); if (b != null) { bookings.remove(b); claimedNights.removeAll(AvailabilityRules.nights(b.from, b.to)); } }
        void cancel(int id) throws VRMSException { if (pickedUp.contains(id)) throw new VRMSException("picked up"); release(id); resync(false); }
        void pickup(int id) { pickedUp.add(id); resync(false); }
        void complete(int id) { release(id); resync(false); pickedUp.remove(id); resync(false); }
        void resync(boolean releaseMaint) { status = StatusRules.vehicleStatus(status, job, !pickedUp.isEmpty(), releaseMaint); }
    }

    static void scenarioModelTests() throws Exception {
        System.out.println("[Booking / maintenance scenarios - logic-level model, same pure rules as the DAOs (NOT the database)]");
        // 1) booking an available vehicle
        VehicleModel v = new VehicleModel();
        check("1. available vehicle can be booked", noThrow(() -> v.book(d(10), d(13))));
        check("1. booking does not change the vehicle's physical status", "Available".equals(v.status));

        // 2) globally Rented vehicle, non-overlapping future dates
        VehicleModel r = new VehicleModel();
        int out = r.book(d(0), d(2)); r.pickup(out);
        check("2. vehicle is globally 'Rented' after pick-up", "Rented".equals(r.status));
        check("2. ...but can still be booked for non-overlapping future dates", noThrow(() -> r.book(d(10), d(12))));
        check("2. ...and is still 'Rented' (physical state unchanged by a future booking)", "Rented".equals(r.status));
        check("2. ...while the dates it is out are refused", throwsType(VRMSException.class, () -> r.book(d(1), d(3))));
        check("2. return day of the current rental can be the pick-up day of the next", noThrow(() -> r.book(d(2), d(4))));

        // 3) overlapping bookings rejected
        VehicleModel o = new VehicleModel(); o.book(d(10), d(13));
        check("3. identical dates rejected", throwsType(VRMSException.class, () -> o.book(d(10), d(13))));
        check("3. partly overlapping (end) rejected", throwsType(VRMSException.class, () -> o.book(d(12), d(15))));
        check("3. partly overlapping (start) rejected", throwsType(VRMSException.class, () -> o.book(d(8), d(11))));
        check("3. enclosing range rejected", throwsType(VRMSException.class, () -> o.book(d(9), d(20))));
        check("3. adjacent ranges accepted on both sides", noThrow(() -> { o.book(d(13), d(15)); o.book(d(8), d(10)); }));

        // 4) maintenance conflicts, both directions
        VehicleModel m = new VehicleModel(); m.book(d(20), d(22));
        check("4. maintenance window overlapping an existing booking is detected",
                AvailabilityRules.maintenanceBlocks(m.bookings.get(0).from, m.bookings.get(0).to, d(21), d(23)));
        m.windows.add(new AvailabilityRules.MaintenanceWindow(d(30), d(32)));
        check("4. booking inside a scheduled maintenance period rejected", throwsType(VRMSException.class, () -> m.book(d(31), d(33))));
        check("4. booking starting on the last maintenance day rejected", throwsType(VRMSException.class, () -> m.book(d(32), d(34))));
        check("4. booking after the maintenance period accepted", noThrow(() -> m.book(d(33), d(35))));
        m.windows.add(new AvailabilityRules.MaintenanceWindow(d(50), null));
        check("4. open-ended maintenance blocks later bookings", throwsType(VRMSException.class, () -> m.book(d(60), d(62))));
        check("4. ...but a booking that returns before it starts is fine", noThrow(() -> m.book(d(45), d(50))));
        VehicleModel oos = new VehicleModel(); oos.status = "Maintenance";
        check("4. vehicle manually taken out of service cannot be booked", throwsType(VRMSException.class, () -> oos.book(d(5), d(6))));

        // 5) cancelling
        VehicleModel c = new VehicleModel(); int cb = c.book(d(10), d(13));
        check("5. before cancel the dates are taken", throwsType(VRMSException.class, () -> c.book(d(11), d(12))));
        c.cancel(cb);
        check("5. after cancel the same dates can be booked again", noThrow(() -> c.book(d(10), d(13))));
        check("5. cancelling does not alter the vehicle status", "Available".equals(c.status));
        VehicleModel c2 = new VehicleModel(); int pb = c2.book(d(0), d(2)); c2.pickup(pb);
        check("5. a picked-up booking cannot be cancelled", throwsType(VRMSException.class, () -> c2.cancel(pb)));

        // 6) completing
        VehicleModel k = new VehicleModel(); int kb = k.book(d(0), d(2)); k.pickup(kb);
        check("6. picked-up vehicle is Rented", "Rented".equals(k.status));
        k.complete(kb);
        check("6. completing returns the vehicle to Available", "Available".equals(k.status));
        check("6. completing frees the dates", noThrow(() -> k.book(d(0), d(2))));
        VehicleModel k2 = new VehicleModel(); int a1 = k2.book(d(0), d(2)); int a2 = k2.book(d(10), d(12)); k2.pickup(a1); k2.complete(a1);
        check("6. completing one booking keeps the other (future) booking reserved", throwsType(VRMSException.class, () -> k2.book(d(11), d(13))) && a2 > 0);

        // 7) concurrency model: whatever order requests arrive in, accepted bookings never share a night
        Random rnd = new Random(7);
        boolean neverDouble = true; int totalAccepted = 0;
        for (int round = 0; round < 3000 && neverDouble; round++) {
            VehicleModel x = new VehicleModel();
            int attempts = 2 + rnd.nextInt(10);
            for (int i = 0; i < attempts; i++) {
                int f = rnd.nextInt(20), len = 1 + rnd.nextInt(6);
                try { x.book(d(f), d(f + len)); totalAccepted++; } catch (VRMSException ignored) { }
            }
            Set<LocalDate> seen = new HashSet<>();
            for (AvailabilityRules.BookedRange b : x.bookings)
                for (LocalDate n : AvailabilityRules.nights(b.from, b.to)) if (!seen.add(n)) neverDouble = false;
        }
        check("7. model: 3,000 random request sequences never produce two bookings sharing a night (" + totalAccepted + " accepted)", neverDouble && totalAccepted > 0);
        System.out.println("  NOTE  real concurrent bookings against MySQL are covered by test/IntegrationTest.java (needs a database)");

        // 8) availability after booking changes
        VehicleModel av = new VehicleModel();
        check("8. initially free", av.conflictFor(d(5), d(7)) == null);
        int ab = av.book(d(5), d(7));
        check("8. after booking: not free for those dates, free for others", av.conflictFor(d(5), d(7)) != null && av.conflictFor(d(7), d(9)) == null);
        av.cancel(ab);
        check("8. after cancel: free again", av.conflictFor(d(5), d(7)) == null);
        av.windows.add(new AvailabilityRules.MaintenanceWindow(d(5), d(6)));
        check("8. after scheduling maintenance: blocked", av.conflictFor(d(5), d(7)) != null);
        av.windows.clear();
        check("8. after the job is removed: free again", av.conflictFor(d(5), d(7)) == null);
    }

    // ───────────────────────────────────────────────────────────
    static void staticSourceChecks() throws Exception {
        System.out.println("[Static source checks]");
        List<Path> files = new ArrayList<>();
        try (java.util.stream.Stream<Path> s = Files.walk(Paths.get("src"))) { s.filter(p -> p.toString().endsWith(".java")).forEach(files::add); }
        boolean noCreateStatement = true, noLiteralCreds = true, noPwLog = true, noPlainPwInUi = true, noStringExec = true;
        for (Path p : files) {
            String s = new String(Files.readAllBytes(p));
            if (s.contains("createStatement(")) noCreateStatement = false;
            if (s.matches("(?s).*executeQuery\\(\\s*[^)\\s].*") || s.matches("(?s).*executeUpdate\\(\\s*[^)\\s].*")) noStringExec = false;
            if (s.contains("\"root\"") || s.contains("jdbc:mysql://localhost")) noLiteralCreds = false;
            if (s.matches("(?s).*System\\.(out|err)\\.print[^;]*[pP]assword.*")) noPwLog = false;
            if (p.getFileName().toString().equals("RegisterFrame.java") && s.contains("\"\\nPassword: \"")) noPlainPwInUi = false;
        }
        check("no java.sql.Statement used (all SQL goes through PreparedStatement)", noCreateStatement);
        check("no executeQuery(String)/executeUpdate(String) calls with raw SQL", noStringExec);
        check("no hard-coded database credentials/URL in source", noLiteralCreds);
        check("passwords are never printed to the console", noPwLog);
        check("registration no longer echoes the password", noPlainPwInUi);
        String bookingSrc = new String(Files.readAllBytes(Paths.get("src/com/vrms/dao/BookingDAO.java")));
        check("booking creation no longer marks the vehicle 'Rented' (status is date-based)", !bookingSrc.contains("SET availability = 'Rented'"));
        check("booking creation inserts the booking_days rows (database-level overlap guard)", bookingSrc.contains("INSERT INTO booking_days"));
        String sqlText = new String(Files.readAllBytes(Paths.get("sql/vrms_database.sql")));
        check("SQL: booking_days has PRIMARY KEY (vehicle_id, night_date)", sqlText.contains("PRIMARY KEY (vehicle_id, night_date)"));
        check("SQL: maintenance_log has expected_end_date", sqlText.contains("expected_end_date DATE NULL"));
        String gi = new String(Files.readAllBytes(Paths.get(".gitignore")));
        check(".gitignore excludes config/db.properties and compiled output", gi.contains("config/db.properties") && gi.contains("*.class"));
        check("example config has placeholders only", new String(Files.readAllBytes(Paths.get("config/db.properties.example"))).contains("your_mysql_password"));
        check("no .class files committed in the project tree", !Files.walk(Paths.get(".")).anyMatch(p -> p.toString().endsWith(".class") && !p.toString().contains("/bin/") && !p.toString().contains("/bin-test/") && !p.toString().contains("/build/") ));
    }
}
