package com.vrms.dao;

import com.vrms.database.DBConnection;
import com.vrms.util.VRMSException;

import java.sql.Connection;
import java.sql.SQLException;

/** Small helpers shared by the DAO classes (transactions, error mapping). */
final class DaoSupport {

    private DaoSupport() {}

    /** A unit of work that runs inside one database transaction. */
    interface TxWork<T> {
        T run(Connection c) throws SQLException, VRMSException;
    }

    /**
     * Runs the work on its own connection with autocommit off.
     * Commits on success, rolls back on ANY failure and rethrows.
     * A transaction chosen as a deadlock victim by MySQL (error 1213) is simply run again (max 3 attempts);
     * the work lambdas only touch the database, so repeating them after a rollback is safe.
     */
    static <T> T inTransaction(TxWork<T> work) throws SQLException, VRMSException {
        int attempt = 0;
        while (true) {
            attempt++;
            try (Connection c = DBConnection.getConnection()) {
                c.setAutoCommit(false);
                try {
                    T result = work.run(c);
                    c.commit();
                    return result;
                } catch (SQLException e) {
                    rollbackQuietly(c);
                    if (e.getErrorCode() == 1213 && attempt < 3) continue;     // deadlock victim: retry
                    throw e;
                } catch (VRMSException | RuntimeException e) {
                    rollbackQuietly(c);
                    throw e;
                }
            }
        }
    }

    /**
     * FIRST statement of every transaction that changes a vehicle's bookings or maintenance: a locking read of the
     * vehicle row. Everybody who works on the same vehicle therefore queues here, in the same order (vehicle first,
     * then booking/maintenance rows), which serialises concurrent bookings and avoids lock-order deadlocks.
     * @return the vehicle's current physical availability
     */
    static String lockVehicle(Connection c, String vehicleId) throws SQLException, VRMSException {
        try (java.sql.PreparedStatement ps = c.prepareStatement(
                "SELECT availability FROM vehicles WHERE vehicle_id = ? FOR UPDATE")) {
            ps.setString(1, vehicleId);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new VRMSException("Vehicle not found.");
                return rs.getString(1);
            }
        }
    }

    /** Plain (non-locking) lookup used to learn which vehicle to lock before locking the booking/job row. */
    static String vehicleIdOf(Connection c, String table, String idColumn, int id) throws SQLException, VRMSException {
        // table / idColumn are fixed constants chosen by the callers in this package, never user input
        try (java.sql.PreparedStatement ps = c.prepareStatement(
                "SELECT vehicle_id FROM " + table + " WHERE " + idColumn + " = ?")) {
            ps.setInt(1, id);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new VRMSException(table.equals("bookings") ? "Booking not found." : "Maintenance record not found.");
                return rs.getString(1);
            }
        }
    }

    /**
     * Recomputes the vehicle's PHYSICAL status from the facts in the database (see StatusRules.vehicleStatus).
     * The caller must already hold the vehicle lock.
     */
    static void syncVehicleStatus(Connection c, String vehicleId, boolean releaseMaintenance) throws SQLException {
        String current;
        try (java.sql.PreparedStatement ps = c.prepareStatement("SELECT availability FROM vehicles WHERE vehicle_id = ? FOR UPDATE")) {
            ps.setString(1, vehicleId);
            try (java.sql.ResultSet rs = ps.executeQuery()) { if (!rs.next()) return; current = rs.getString(1); }
        }
        boolean job = exists(c, "SELECT 1 FROM maintenance_log WHERE vehicle_id = ? AND status = 'In Progress' FOR UPDATE", vehicleId);
        boolean out = exists(c, "SELECT 1 FROM bookings WHERE vehicle_id = ? AND status = 'Confirmed' AND pickup_at IS NOT NULL FOR UPDATE", vehicleId);
        String target = com.vrms.util.StatusRules.vehicleStatus(current, job, out, releaseMaintenance);
        if (!target.equals(current)) {
            try (java.sql.PreparedStatement ps = c.prepareStatement("UPDATE vehicles SET availability = ? WHERE vehicle_id = ?")) {
                ps.setString(1, target);
                ps.setString(2, vehicleId);
                ps.executeUpdate();
            }
        }
    }

    private static boolean exists(Connection c, String sql, String param) throws SQLException {
        try (java.sql.PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, param);
            try (java.sql.ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    static void rollbackQuietly(Connection c) {
        try { c.rollback(); } catch (SQLException ignored) { }
    }

    /** MySQL error 1062 = duplicate entry for a UNIQUE / PRIMARY key (also looks inside batch exceptions and causes). */
    static boolean isDuplicateKey(SQLException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException) {
                SQLException se = (SQLException) t;
                if (se.getErrorCode() == 1062) return true;
                if ("23000".equals(se.getSQLState()) && String.valueOf(se.getMessage()).contains("Duplicate")) return true;
            }
            if (t.getCause() == t) break;
        }
        return false;
    }

    /** MySQL errors 1451/1452 = foreign-key violation. */
    static boolean isForeignKey(SQLException e) {
        return e.getErrorCode() == 1451 || e.getErrorCode() == 1452;
    }

    /** Escapes % and _ so user search text is matched literally by LIKE ... ESCAPE '\\'. */
    static String likePattern(String keyword) {
        String k = keyword == null ? "" : keyword.trim();
        k = k.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + k + "%";
    }

    /** Id of the customer profile that belongs to the logged-in user (0 if none). */
    static int currentCustomerId(Connection c, int userId) throws SQLException {
        try (java.sql.PreparedStatement ps =
                     c.prepareStatement("SELECT customer_id FROM customers WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (java.sql.ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }
}
