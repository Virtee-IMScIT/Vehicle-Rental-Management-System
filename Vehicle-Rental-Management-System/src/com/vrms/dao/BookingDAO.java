package com.vrms.dao;

import com.vrms.database.DBConnection;
import com.vrms.model.Booking;
import com.vrms.util.*;

import java.sql.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Bookings. Every multi-table change (booking + advance payment + vehicle status)
 * runs in ONE transaction, prices are always recalculated here from the vehicle's
 * stored rent (never trusted from the GUI), and ownership is checked per user.
 *
 * A vehicle is bookable for a period when no other Pending/Confirmed booking shares a night with it and no
 * maintenance period covers it - decided from the DATES (see AvailabilityChecker), not from the vehicle's global
 * status. A vehicle that is out on rent today can therefore still be booked for later, non-overlapping dates.
 * The vehicle's status only reflects the physical situation: Rented = picked up and not yet returned.
 *
 *   STAFF    : create bookings for any customer, view all, complete, cancel, confirm pickup
 *   CUSTOMER : create / view / cancel only their own bookings
 *   ADMIN    : view all, complete, cancel, confirm pickup (does not create bookings)
 */
public class BookingDAO {

    private static final String SELECT =
        "SELECT b.*, c.full_name AS customer_name, v.vehicle_name, v.vehicle_type, " +
        "       u.full_name AS booked_by_name, " +
        "       (SELECT COALESCE(SUM(p.amount),0) FROM payments p WHERE p.booking_id = b.booking_id AND p.is_verified = TRUE) AS paid_total, " +
        "       (SELECT COALESCE(SUM(p.amount),0) FROM payments p WHERE p.booking_id = b.booking_id) AS declared_total " +
        "FROM bookings b " +
        "JOIN customers c ON b.customer_id = c.customer_id " +
        "JOIN vehicles  v ON b.vehicle_id  = v.vehicle_id " +
        "LEFT JOIN users u ON b.booked_by  = u.id ";

    public static final class RevenueRow {
        public final String vehicleType; public final int bookings; public final double revenue; public final double fines;
        RevenueRow(String t, int b, double r, double f) { vehicleType = t; bookings = b; revenue = r; fines = f; }
    }

    public static final class VehicleUsage {
        public final String vehicleId, vehicleName; public final int bookings; public final double revenue;
        VehicleUsage(String id, String n, int b, double r) { vehicleId = id; vehicleName = n; bookings = b; revenue = r; }
    }

    // ── CREATE ───────────────────────────────────────────────
    /**
     * Creates a Confirmed booking, records the advance (if any) and marks the vehicle Rented — atomically.
     * Customer-entered advances are stored UNVERIFIED (see PaymentDAO.verifyPayment); staff-entered ones are verified.
     *
     * @param b       customerId, vehicleId, fromDate, toDate, advancePaid, notes are read; totals are recomputed
     * @param payMode "Cash" or "UPI"
     * @param txnRef  unique token for this submission (prevents double-submit duplicates)
     * @return new booking id
     */
    public int createBooking(Booking b, String payMode, String txnRef) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("STAFF", "CUSTOMER");
        int uid = SessionManager.requireUserId();
        boolean byStaff = SessionManager.isStaff();

        Validator.oneOf(payMode, "Payment mode", "Cash", "UPI");
        LocalDate from = Validator.date(b.getFromDate(), "Pickup date");
        LocalDate to   = Validator.date(b.getToDate(),   "Return date");
        if (from.isBefore(LocalDate.now())) throw new VRMSException("Pickup date cannot be in the past.");
        if (!to.isAfter(from))              throw new VRMSException("Return date must be after the pickup date.");
        int days = (int) ChronoUnit.DAYS.between(from, to);
        SessionManager.validateDays(days);
        double advance = Validator.nonNegativeAmount(b.getAdvancePaid(), "Advance amount");
        Validator.maxLen(b.getNotes(), 500, "Notes");

        return DaoSupport.inTransaction(c -> {
            // 1) Lock the vehicle row FIRST: all bookings/maintenance changes for this vehicle queue here.
            DaoSupport.lockVehicle(c, b.getVehicleId());

            if (!byStaff && DaoSupport.currentCustomerId(c, uid) != b.getCustomerId())
                throw new AccessDeniedException("You can only create bookings for your own customer profile.");
            if (!UserDAO.exists(c, "SELECT 1 FROM customers WHERE customer_id = ? AND is_active = TRUE", b.getCustomerId()))
                throw new VRMSException("Customer not found or inactive.");

            double rent;
            try (PreparedStatement ps = c.prepareStatement("SELECT rent_per_day FROM vehicles WHERE vehicle_id = ?")) {
                ps.setString(1, b.getVehicleId());
                try (ResultSet rs = ps.executeQuery()) { rs.next(); rent = rs.getDouble(1); }
            }

            // 2) Date-based availability (bookings + maintenance) using locking reads.
            String conflict = AvailabilityChecker.conflict(c, b.getVehicleId(), from, to, true);
            if (conflict != null) throw new VRMSException(conflict);

            PricingEngine.PriceResult pr = PricingEngine.calculate(rent, days, from.toString());
            if (advance > pr.totalRent + 0.0001)
                throw new VRMSException(String.format("Advance (%.2f) cannot exceed the total rent (%.2f).", advance, pr.totalRent));

            double verifiedAdvance = byStaff ? advance : 0;
            int bookingId;
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO bookings (customer_id, vehicle_id, from_date, to_date, num_days, base_rent, " +
                    "weekend_surcharge, long_rental_discount, total_rent, advance_paid, advance_payment_mode, " +
                    "balance_due, status, booked_by, notes) VALUES (?,?,?,?,?,?,?,?,?,?,?,?, 'Confirmed', ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, b.getCustomerId());
                ps.setString(2, b.getVehicleId());
                ps.setDate(3, Date.valueOf(from));
                ps.setDate(4, Date.valueOf(to));
                ps.setInt(5, days);
                ps.setDouble(6, pr.baseRent);
                ps.setDouble(7, pr.weekendSurcharge);
                ps.setDouble(8, pr.discountAmount);
                ps.setDouble(9, pr.totalRent);
                ps.setDouble(10, advance);
                ps.setString(11, payMode);
                ps.setDouble(12, Math.max(0, pr.totalRent - verifiedAdvance));
                ps.setInt(13, uid);
                ps.setString(14, b.getNotes());
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) {
                    if (!k.next()) throw new SQLException("Booking was not created.");
                    bookingId = k.getInt(1);
                }
            }

            // 3) Final authority: one row per rented night; the primary key (vehicle_id, night_date) rejects overlaps.
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO booking_days (vehicle_id, night_date, booking_id) VALUES (?,?,?)")) {
                for (LocalDate night : AvailabilityRules.nights(from, to)) {
                    ps.setString(1, b.getVehicleId());
                    ps.setDate(2, Date.valueOf(night));
                    ps.setInt(3, bookingId);
                    ps.addBatch();
                }
                ps.executeBatch();
            } catch (SQLException e) {
                if (DaoSupport.isDuplicateKey(e))
                    throw new VRMSException("Another booking for this vehicle was just confirmed for overlapping dates. Please choose different dates.");
                throw e;
            }

            if (advance > 0) {
                try {
                    PaymentDAO.insertPayment(c, bookingId, advance, payMode, uid, txnRef, byStaff,
                            byStaff ? "Advance recorded by staff" : "Advance declared by customer - awaiting staff verification");
                } catch (SQLException e) {
                    if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("This booking was already submitted (duplicate submission).");
                    throw e;
                }
            }
            // The vehicle's physical status is NOT changed here: it becomes 'Rented' at pick-up.
            return bookingId;
        });
    }

    // ── READ ─────────────────────────────────────────────────
    public List<Booking> getAllBookingsWithDetails() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return query(SELECT + "ORDER BY b.booking_id DESC");
    }

    public List<Booking> getBookingsByStatus(String status) throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return query(SELECT + "WHERE b.status = ? ORDER BY b.booking_id DESC", status);
    }

    /** ADMIN/STAFF: any customer. CUSTOMER: only their own id (otherwise AccessDeniedException). */
    public List<Booking> getBookingsByCustomer(int customerId) throws SQLException {
        int uid = SessionManager.requireUserId();
        if (SessionManager.isCustomer()) {
            try (Connection c = DBConnection.getConnection()) {
                if (DaoSupport.currentCustomerId(c, uid) != customerId)
                    throw new AccessDeniedException("You can only view your own bookings.");
            }
        }
        return query(SELECT + "WHERE b.customer_id = ? ORDER BY b.booking_id DESC", customerId);
    }

    // ── STATE CHANGES ────────────────────────────────────────
    /** Customer (own booking, before pick-up) or STAFF/ADMIN cancels; the booked nights are released immediately. */
    public void cancelBooking(int bookingId) throws SQLException, VRMSException {
        int uid = SessionManager.requireUserId();
        DaoSupport.inTransaction(c -> {
            String vehicleId = DaoSupport.vehicleIdOf(c, "bookings", "booking_id", bookingId);
            DaoSupport.lockVehicle(c, vehicleId);                 // vehicle first, then the booking row (fixed lock order)
            String status; int customerId; Timestamp pickup;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT status, customer_id, pickup_at FROM bookings WHERE booking_id = ? FOR UPDATE")) {
                ps.setInt(1, bookingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("Booking not found.");
                    status = rs.getString(1); customerId = rs.getInt(2); pickup = rs.getTimestamp(3);
                }
            }
            if (SessionManager.isCustomer() && DaoSupport.currentCustomerId(c, uid) != customerId)
                throw new AccessDeniedException("You can only cancel your own bookings.");
            if (!SessionManager.hasRole("ADMIN", "STAFF", "CUSTOMER"))
                throw new AccessDeniedException("Not allowed.");
            if (!"Pending".equals(status) && !"Confirmed".equals(status))
                throw new VRMSException("Only Pending or Confirmed bookings can be cancelled (this one is " + status + ").");
            if (pickup != null)
                throw new VRMSException("The vehicle has already been picked up. Complete the booking instead.");
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE bookings SET status = 'Cancelled', balance_due = 0 WHERE booking_id = ?")) {
                ps.setInt(1, bookingId);
                ps.executeUpdate();
            }
            releaseNights(c, bookingId);
            // A booking that was never picked up never changed the vehicle's physical status.
            return null;
        });
    }

    /** STAFF/ADMIN: hand the vehicle over (records the pick-up time; the vehicle becomes 'Rented'). */
    public void confirmPickup(int bookingId) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        DaoSupport.inTransaction(c -> {
            String vehicleId = DaoSupport.vehicleIdOf(c, "bookings", "booking_id", bookingId);
            String availability = DaoSupport.lockVehicle(c, vehicleId);
            String status; Timestamp pickup; LocalDate from, to;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT status, pickup_at, from_date, to_date FROM bookings WHERE booking_id = ? FOR UPDATE")) {
                ps.setInt(1, bookingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("Booking not found.");
                    status = rs.getString(1); pickup = rs.getTimestamp(2);
                    from = rs.getDate(3).toLocalDate(); to = rs.getDate(4).toLocalDate();
                }
            }
            if (!"Confirmed".equals(status)) throw new VRMSException("Only Confirmed bookings can be picked up (this one is " + status + ").");
            if (pickup != null) throw new VRMSException("Pick-up was already confirmed for this booking.");
            LocalDate today = LocalDate.now();
            if (today.isBefore(from))
                throw new VRMSException("This booking starts on " + from + ". Pick-up cannot be confirmed before that date.");
            if (today.isAfter(to))
                throw new VRMSException("The booked return date (" + to + ") has passed. Cancel this booking or complete it.");
            if ("Maintenance".equals(availability))
                throw new VRMSException("The vehicle is under maintenance and cannot be handed over.");
            if ("Rented".equals(availability))
                throw new VRMSException("The vehicle is still out with another customer (not yet returned).");
            try (PreparedStatement ps = c.prepareStatement("UPDATE bookings SET pickup_at = NOW() WHERE booking_id = ?")) {
                ps.setInt(1, bookingId);
                ps.executeUpdate();
            }
            DaoSupport.syncVehicleStatus(c, vehicleId, false);    // -> Rented
            return null;
        });
    }

    /**
     * STAFF/ADMIN: complete a booking on the actual return date. The late fine is calculated here
     * (extra days x fine/day), balance_due is recomputed from verified payments, the reserved nights are released and the
     * vehicle's physical status is re-derived (Rented -> Available).
     */
    public void completeBookingWithFine(int bookingId, String actualReturnDate) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        LocalDate actual = Validator.date(actualReturnDate, "Actual return date");
        if (actual.isAfter(LocalDate.now()))
            throw new VRMSException("Actual return date cannot be in the future.");
        DaoSupport.inTransaction(c -> {
            String vehicleId = DaoSupport.vehicleIdOf(c, "bookings", "booking_id", bookingId);
            DaoSupport.lockVehicle(c, vehicleId);
            String status; LocalDate from, to; double rent; Timestamp pickup;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT b.status, b.from_date, b.to_date, v.rent_per_day, b.pickup_at " +
                    "FROM bookings b JOIN vehicles v ON v.vehicle_id = b.vehicle_id WHERE b.booking_id = ? FOR UPDATE")) {
                ps.setInt(1, bookingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("Booking not found.");
                    status = rs.getString(1);
                    from = rs.getDate(2).toLocalDate(); to = rs.getDate(3).toLocalDate();
                    rent = rs.getDouble(4); pickup = rs.getTimestamp(5);
                }
            }
            if (!"Confirmed".equals(status))
                throw new VRMSException("Only Confirmed bookings can be completed (this one is " + status + ").");
            if (actual.isBefore(from))
                throw new VRMSException("Actual return date cannot be before the pickup date (" + from + ").");

            PricingEngine.LateFineResult fine = PricingEngine.calculateLateFine(to.toString(), actual.toString(), rent);
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE bookings SET status = 'Completed', actual_return_date = ?, late_fine = ?, extra_days = ?, " +
                    "pickup_at = COALESCE(pickup_at, NOW()) WHERE booking_id = ?")) {
                ps.setDate(1, Date.valueOf(actual));
                ps.setDouble(2, fine.totalFine);
                ps.setInt(3, fine.extraDays);
                ps.setInt(4, bookingId);
                ps.executeUpdate();
            }
            PaymentDAO.recomputeBalance(c, bookingId);
            releaseNights(c, bookingId);
            // Only a booking that was really picked up can have made the vehicle 'Rented'.
            if (pickup != null) DaoSupport.syncVehicleStatus(c, vehicleId, false);
            return null;
        });
    }

    /** Frees the nights reserved for a booking (cancel / complete). */
    private static void releaseNights(Connection c, int bookingId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM booking_days WHERE booking_id = ?")) {
            ps.setInt(1, bookingId);
            ps.executeUpdate();
        }
    }

    // ── STATISTICS / REPORTS (ADMIN, STAFF) ──────────────────
    public int getTotalBookings() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return scalarInt("SELECT COUNT(*) FROM bookings");
    }

    /** Bookings currently Confirmed (vehicle out or reserved). */
    public int getActiveBookings() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return scalarInt("SELECT COUNT(*) FROM bookings WHERE status = 'Confirmed'");
    }

    /** Booked revenue = rent + late fines of Confirmed and Completed bookings (cancelled ones excluded). */
    public double getTotalRevenue() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return scalarDouble("SELECT COALESCE(SUM(total_rent + late_fine),0) FROM bookings WHERE status IN ('Confirmed','Completed')");
    }

    /** Revenue by vehicle type for bookings whose pick-up date lies in [from, to]. */
    public List<RevenueRow> getRevenueReport(String fromDate, String toDate) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        LocalDate f = Validator.date(fromDate, "From date");
        LocalDate t = Validator.date(toDate, "To date");
        if (t.isBefore(f)) throw new VRMSException("'To' date cannot be before 'From' date.");
        List<RevenueRow> rows = new ArrayList<>();
        String sql = "SELECT v.vehicle_type, COUNT(*) AS cnt, SUM(b.total_rent + b.late_fine) AS revenue, SUM(b.late_fine) AS fines " +
                     "FROM bookings b JOIN vehicles v ON v.vehicle_id = b.vehicle_id " +
                     "WHERE b.status IN ('Confirmed','Completed') AND b.from_date BETWEEN ? AND ? " +
                     "GROUP BY v.vehicle_type ORDER BY revenue DESC";
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(f));
            ps.setDate(2, Date.valueOf(t));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next())
                    rows.add(new RevenueRow(rs.getString(1), rs.getInt(2), rs.getDouble(3), rs.getDouble(4)));
            }
        }
        return rows;
    }

    /** One query: booking count and revenue per vehicle (Confirmed + Completed). */
    public List<VehicleUsage> getVehicleUsage() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        List<VehicleUsage> rows = new ArrayList<>();
        String sql = "SELECT v.vehicle_id, v.vehicle_name, COUNT(b.booking_id), COALESCE(SUM(b.total_rent + b.late_fine),0) " +
                     "FROM vehicles v LEFT JOIN bookings b ON b.vehicle_id = v.vehicle_id AND b.status IN ('Confirmed','Completed') " +
                     "GROUP BY v.vehicle_id, v.vehicle_name ORDER BY v.vehicle_id";
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) rows.add(new VehicleUsage(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getDouble(4)));
        }
        return rows;
    }

    // ── helpers ──────────────────────────────────────────────
    private int scalarInt(String sql) throws SQLException {
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : 0; }
    }

    private double scalarDouble(String sql) throws SQLException {
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getDouble(1) : 0; }
    }

    private List<Booking> query(String sql, Object... params) throws SQLException {
        List<Booking> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    private Booking map(ResultSet rs) throws SQLException {
        Booking b = new Booking();
        b.setBookingId(rs.getInt("booking_id"));
        b.setCustomerId(rs.getInt("customer_id"));
        b.setVehicleId(rs.getString("vehicle_id"));
        b.setFromDate(rs.getString("from_date"));
        b.setToDate(rs.getString("to_date"));
        b.setNumDays(rs.getInt("num_days"));
        b.setBaseRent(rs.getDouble("base_rent"));
        b.setWeekendSurcharge(rs.getDouble("weekend_surcharge"));
        b.setLongRentalDiscount(rs.getDouble("long_rental_discount"));
        b.setTotalRent(rs.getDouble("total_rent"));
        b.setAdvancePaid(rs.getDouble("advance_paid"));
        b.setBalanceDue(rs.getDouble("balance_due"));
        b.setLateFine(rs.getDouble("late_fine"));
        b.setExtraDays(rs.getInt("extra_days"));
        b.setStatus(rs.getString("status"));
        b.setBookingDate(rs.getString("booking_date"));
        b.setActualReturnDate(rs.getString("actual_return_date"));
        b.setPickupAt(rs.getString("pickup_at"));
        b.setBookedBy(rs.getInt("booked_by"));
        b.setNotes(rs.getString("notes"));
        b.setCustomerName(rs.getString("customer_name"));
        b.setVehicleName(rs.getString("vehicle_name"));
        b.setVehicleType(rs.getString("vehicle_type"));
        b.setBookedByName(rs.getString("booked_by_name"));
        b.setPaidTotal(rs.getDouble("paid_total"));
        b.setDeclaredTotal(rs.getDouble("declared_total"));
        return b;
    }
}
