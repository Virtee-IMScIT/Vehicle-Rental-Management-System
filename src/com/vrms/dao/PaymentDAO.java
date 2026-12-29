package com.vrms.dao;

import com.vrms.database.DBConnection;
import com.vrms.model.Payment;
import com.vrms.util.*;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Payments. Recording / verifying is ADMIN + STAFF only. A customer can read the payments of THEIR OWN
 * bookings only (checked here).
 *
 * Verified vs. unverified: a payment that a customer merely DECLARES (e.g. "I paid by UPI")
 * is stored with is_verified = 0 and does NOT reduce balance_due until staff verify it.
 */
public class PaymentDAO {

    private static final String SELECT =
        "SELECT p.payment_id, p.booking_id, p.amount, p.payment_mode, p.payment_date, p.received_by, " +
        "       u.full_name AS received_by_name, p.remarks, p.is_verified, p.txn_ref " +
        "FROM payments p LEFT JOIN users u ON p.received_by = u.id ";

    // ── CREATE ───────────────────────────────────────────────
    /**
     * Records a verified payment against a Confirmed or Completed booking.
     * The amount must be > 0 and may not exceed the amount still outstanding
     * (rent + late fine - all payments recorded so far). Exact duplicates are rejected.
     */
    public boolean addPayment(Payment p) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        int uid = SessionManager.requireUserId();
        Validator.oneOf(p.getPaymentMode(), "Payment mode", "Cash", "Card", "UPI", "NetBanking");
        double amount = Validator.positiveAmount(p.getAmount(), "Amount");
        Validator.maxLen(p.getRemarks(), 255, "Remarks");
        String ref = (p.getTxnRef() == null || p.getTxnRef().trim().isEmpty())
                ? UUID.randomUUID().toString() : p.getTxnRef().trim();

        return DaoSupport.inTransaction(c -> {
            String status; double total, fine;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT status, total_rent, late_fine FROM bookings WHERE booking_id = ? FOR UPDATE")) {
                ps.setInt(1, p.getBookingId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("Booking not found.");
                    status = rs.getString(1); total = rs.getDouble(2); fine = rs.getDouble(3);
                }
            }
            if (!"Confirmed".equals(status) && !"Completed".equals(status))
                throw new VRMSException("Payments can only be recorded for Confirmed or Completed bookings (this one is " + status + ").");

            double outstanding = round2(total + fine - sumPayments(c, p.getBookingId(), false));
            if (outstanding <= 0)
                throw new VRMSException("This booking is already fully paid.");
            if (amount > outstanding + 0.004)
                throw new VRMSException(String.format("Amount %.2f is more than the outstanding balance %.2f.", amount, outstanding));

            if (UserDAO.exists(c,
                    "SELECT 1 FROM payments WHERE booking_id = ? AND amount = ? AND payment_mode = ? AND received_by = ? " +
                    "AND payment_date > (NOW() - INTERVAL 10 SECOND)", p.getBookingId(), amount, p.getPaymentMode(), uid))
                throw new VRMSException("An identical payment was just recorded. Duplicate entry blocked.");

            try {
                insertPayment(c, p.getBookingId(), amount, p.getPaymentMode(), uid, ref, true, p.getRemarks());
            } catch (SQLException e) {
                if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("This payment was already recorded (duplicate submission).");
                throw e;
            }
            recomputeBalance(c, p.getBookingId());
            return true;
        });
    }

    /** ADMIN/STAFF confirm that a customer-declared payment really arrived. */
    public void verifyPayment(int paymentId) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        int uid = SessionManager.requireUserId();
        DaoSupport.inTransaction(c -> {
            int bookingId; boolean verified;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT booking_id, is_verified FROM payments WHERE payment_id = ? FOR UPDATE")) {
                ps.setInt(1, paymentId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("Payment not found.");
                    bookingId = rs.getInt(1); verified = rs.getBoolean(2);
                }
            }
            if (verified) throw new VRMSException("This payment is already verified.");
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE payments SET is_verified = TRUE, received_by = ?, remarks = CONCAT(COALESCE(remarks,''), ' [verified by staff]') " +
                    "WHERE payment_id = ?")) {
                ps.setInt(1, uid);
                ps.setInt(2, paymentId);
                ps.executeUpdate();
            }
            recomputeBalance(c, bookingId);
            return null;
        });
    }

    /** ADMIN/STAFF reject a customer-declared payment that did not arrive (only unverified ones can be removed). */
    public void rejectUnverifiedPayment(int paymentId) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        DaoSupport.inTransaction(c -> {
            int bookingId; boolean verified;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT booking_id, is_verified FROM payments WHERE payment_id = ? FOR UPDATE")) {
                ps.setInt(1, paymentId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("Payment not found.");
                    bookingId = rs.getInt(1); verified = rs.getBoolean(2);
                }
            }
            if (verified) throw new VRMSException("Verified payments cannot be removed.");
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM payments WHERE payment_id = ?")) {
                ps.setInt(1, paymentId);
                ps.executeUpdate();
            }
            recomputeBalance(c, bookingId);
            return null;
        });
    }

    // ── READ ─────────────────────────────────────────────────
    public List<Payment> getAllPayments() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return query(SELECT + "ORDER BY p.payment_id DESC");
    }

    /** ADMIN/STAFF: any booking. CUSTOMER: only payments of their own bookings. */
    public List<Payment> getPaymentsByBooking(int bookingId) throws SQLException {
        int uid = SessionManager.requireUserId();
        if (SessionManager.isCustomer()) {
            try (Connection c = DBConnection.getConnection()) {
                int mine = DaoSupport.currentCustomerId(c, uid);
                if (!UserDAO.exists(c, "SELECT 1 FROM bookings WHERE booking_id = ? AND customer_id = ?", bookingId, mine))
                    throw new AccessDeniedException("You can only view payments of your own bookings.");
            }
        }
        return query(SELECT + "WHERE p.booking_id = ? ORDER BY p.payment_id", bookingId);
    }

    /** Sum of VERIFIED payments. */
    public double getTotalCollected() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        try (Connection c = DBConnection.getConnection()) {
            return sumWhere(c, "SELECT COALESCE(SUM(amount),0) FROM payments WHERE is_verified = TRUE");
        }
    }

    /** Sum of customer-declared payments still waiting for verification. */
    public double getTotalPendingVerification() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        try (Connection c = DBConnection.getConnection()) {
            return sumWhere(c, "SELECT COALESCE(SUM(amount),0) FROM payments WHERE is_verified = FALSE");
        }
    }

    // ── shared by BookingDAO (same transaction) ──────────────
    static void insertPayment(Connection c, int bookingId, double amount, String mode, int userId,
                              String txnRef, boolean verified, String remarks) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO payments (booking_id, amount, payment_mode, received_by, remarks, is_verified, txn_ref) " +
                "VALUES (?,?,?,?,?,?,?)")) {
            ps.setInt(1, bookingId);
            ps.setDouble(2, amount);
            ps.setString(3, mode);
            ps.setInt(4, userId);
            ps.setString(5, remarks);
            ps.setBoolean(6, verified);
            if (txnRef == null) ps.setNull(7, Types.VARCHAR); else ps.setString(7, txnRef);
            ps.executeUpdate();
        }
    }

    /** balance_due = rent + late fine - VERIFIED payments (never below 0; 0 for cancelled bookings). */
    static void recomputeBalance(Connection c, int bookingId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE bookings b SET b.balance_due = CASE WHEN b.status = 'Cancelled' THEN 0 ELSE GREATEST(0, " +
                "b.total_rent + b.late_fine - (SELECT COALESCE(SUM(p.amount),0) FROM payments p " +
                "WHERE p.booking_id = b.booking_id AND p.is_verified = TRUE)) END WHERE b.booking_id = ?")) {
            ps.setInt(1, bookingId);
            ps.executeUpdate();
        }
    }

    private static double sumPayments(Connection c, int bookingId, boolean verifiedOnly) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COALESCE(SUM(amount),0) FROM payments WHERE booking_id = ?" + (verifiedOnly ? " AND is_verified = TRUE" : ""))) {
            ps.setInt(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getDouble(1); }
        }
    }

    private static double sumWhere(Connection c, String sql) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getDouble(1) : 0;
        }
    }

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }

    private List<Payment> query(String sql, Object... params) throws SQLException {
        List<Payment> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Payment p = new Payment();
                    p.setPaymentId(rs.getInt("payment_id"));
                    p.setBookingId(rs.getInt("booking_id"));
                    p.setAmount(rs.getDouble("amount"));
                    p.setPaymentMode(rs.getString("payment_mode"));
                    p.setPaymentDate(rs.getString("payment_date"));
                    p.setReceivedBy(rs.getInt("received_by"));
                    p.setReceivedByName(rs.getString("received_by_name"));
                    p.setRemarks(rs.getString("remarks"));
                    p.setVerified(rs.getBoolean("is_verified"));
                    p.setTxnRef(rs.getString("txn_ref"));
                    list.add(p);
                }
            }
        }
        return list;
    }
}
