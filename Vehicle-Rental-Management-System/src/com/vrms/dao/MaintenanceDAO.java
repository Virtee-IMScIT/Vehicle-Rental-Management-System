package com.vrms.dao;

import com.vrms.database.DBConnection;
import com.vrms.model.MaintenanceLog;
import com.vrms.util.*;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Maintenance jobs (ADMIN + STAFF).
 *
 * Job status flow (enforced by StatusRules.canTransition):  Scheduled -> In Progress -> Completed.
 *
 * A job blocks bookings for its period (start_date .. end / expected end / open-ended). Therefore:
 *   - a job cannot be created or started while a Pending/Confirmed booking falls inside its period,
 *   - and a vehicle that is out on rent cannot be started on maintenance.
 * The vehicle's physical status (Available / Rented / Maintenance) is re-derived from the data inside the same
 * transaction after every change (DaoSupport.syncVehicleStatus), so it can never be left stuck.
 * Locking order is always: vehicle row first, then the job row (same order as BookingDAO).
 */
public class MaintenanceDAO {

    private static final String SELECT =
        "SELECT m.log_id, m.vehicle_id, v.vehicle_name, m.maintenance_type, m.description, m.cost, " +
        "       m.start_date, m.expected_end_date, m.end_date, m.technician, m.status, m.logged_by_name, m.logged_at " +
        "FROM maintenance_log m JOIN vehicles v ON v.vehicle_id = m.vehicle_id ";

    /**
     * @param startNow true  -> job is created 'In Progress' (start date must not be in the future) and the vehicle is
     *                          moved to Maintenance (refused if the vehicle is currently out on rent);
     *                 false -> job is created 'Scheduled'; it already blocks bookings for its period.
     * Refused when an existing booking falls inside the job's period (cancel or move that booking first).
     */
    public boolean addLog(MaintenanceLog log, boolean startNow) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        Validator.notEmpty(log.getMaintenanceType(), "Maintenance type");
        Validator.maxLen(log.getMaintenanceType(), 100, "Maintenance type");
        Validator.maxLen(log.getTechnician(), 100, "Technician");
        Validator.maxLen(log.getDescription(), 1000, "Description");
        LocalDate start = Validator.date(log.getStartDate(), "Start date");
        double cost = Validator.nonNegativeAmount(log.getCost(), "Cost");
        String ee = log.getExpectedEndDate();
        LocalDate expectedEnd = (ee == null || ee.trim().isEmpty()) ? null : Validator.date(ee, "Expected end date");
        if (expectedEnd != null && expectedEnd.isBefore(start))
            throw new VRMSException("Expected end date cannot be before the start date.");
        if (startNow && start.isAfter(LocalDate.now()))
            throw new VRMSException("A job that starts in the future must be saved as 'Scheduled' (untick 'start now').");
        String loggedBy = SessionManager.getCurrentUser().getFullName();

        return DaoSupport.inTransaction(c -> {
            String availability = DaoSupport.lockVehicle(c, log.getVehicleId());
            if (startNow && "Rented".equals(availability))
                throw new VRMSException("This vehicle is currently out on rent. Schedule the job instead, or start it after the vehicle is returned.");
            rejectIfBookingsInside(c, log.getVehicleId(), start, expectedEnd);

            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO maintenance_log (vehicle_id, maintenance_type, description, cost, start_date, expected_end_date, " +
                    "technician, status, logged_by_name) VALUES (?,?,?,?,?,?,?,?,?)")) {
                ps.setString(1, log.getVehicleId());
                ps.setString(2, log.getMaintenanceType().trim());
                ps.setString(3, log.getDescription());
                ps.setDouble(4, cost);
                ps.setDate(5, Date.valueOf(start));
                if (expectedEnd == null) ps.setNull(6, Types.DATE); else ps.setDate(6, Date.valueOf(expectedEnd));
                ps.setString(7, log.getTechnician());
                ps.setString(8, startNow ? "In Progress" : "Scheduled");
                ps.setString(9, loggedBy);
                ps.executeUpdate();
            }
            DaoSupport.syncVehicleStatus(c, log.getVehicleId(), false);
            return true;
        });
    }

    /** Scheduled -> In Progress; the vehicle moves to Maintenance (refused while it is out on rent). */
    public void startLog(int logId) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        DaoSupport.inTransaction(c -> {
            String vehicleId = DaoSupport.vehicleIdOf(c, "maintenance_log", "log_id", logId);
            String availability = DaoSupport.lockVehicle(c, vehicleId);
            Job job = lockJob(c, logId);
            if (!StatusRules.canTransition(job.status, "In Progress"))
                throw new VRMSException("Only Scheduled jobs can be started (this one is " + job.status + ").");
            if (job.start.isAfter(LocalDate.now()))
                throw new VRMSException("This job is scheduled to start on " + job.start + ". It cannot be started earlier.");
            if ("Rented".equals(availability))
                throw new VRMSException("The vehicle is currently out on rent. Start the job after it is returned.");
            rejectIfBookingsInside(c, vehicleId, job.start, job.expectedEnd);
            setStatus(c, logId, "In Progress");
            DaoSupport.syncVehicleStatus(c, vehicleId, false);     // -> Maintenance
            return null;
        });
    }

    /**
     * In Progress -> Completed. The vehicle becomes Available again unless another job is still In Progress
     * (or the vehicle is out on rent).
     * @return ids of Pending/Confirmed bookings that overlap the job's REAL period (the job overran its expected end
     *         into a booking). The job is still completed - the work is done - but staff must contact these customers.
     */
    public List<Integer> completeLog(int logId, String endDate) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        LocalDate end = Validator.date(endDate, "End date");
        if (end.isAfter(LocalDate.now())) throw new VRMSException("End date cannot be in the future.");
        return DaoSupport.inTransaction(c -> {
            String vehicleId = DaoSupport.vehicleIdOf(c, "maintenance_log", "log_id", logId);
            DaoSupport.lockVehicle(c, vehicleId);
            Job job = lockJob(c, logId);
            if (!StatusRules.canTransition(job.status, "Completed"))
                throw new VRMSException("Only jobs that are 'In Progress' can be completed (this one is " + job.status +
                        (job.status.equals("Scheduled") ? ") - start it first." : ")."));
            if (end.isBefore(job.start))
                throw new VRMSException("End date cannot be before the start date (" + job.start + ").");

            // Check booking conflicts BEFORE releasing the vehicle (so staff are warned about an overrun)
            List<Integer> overrun = new ArrayList<>();
            for (AvailabilityRules.BookedRange b : AvailabilityChecker.activeBookings(c, vehicleId, true))
                if (AvailabilityRules.maintenanceBlocks(b.from, b.to, job.start, end)) overrun.add(b.bookingId);

            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE maintenance_log SET status = 'Completed', end_date = ? WHERE log_id = ?")) {
                ps.setDate(1, Date.valueOf(end));
                ps.setInt(2, logId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement("UPDATE vehicles SET last_serviced = ? WHERE vehicle_id = ?")) {
                ps.setDate(1, Date.valueOf(end));
                ps.setString(2, vehicleId);
                ps.executeUpdate();
            }
            DaoSupport.syncVehicleStatus(c, vehicleId, true);
            return overrun;
        });
    }

    /** Deleting a job that is In Progress also frees the vehicle (if no other job is running). */
    public boolean deleteLog(int logId) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return DaoSupport.inTransaction(c -> {
            String vehicleId = DaoSupport.vehicleIdOf(c, "maintenance_log", "log_id", logId);
            DaoSupport.lockVehicle(c, vehicleId);
            Job job = lockJob(c, logId);
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM maintenance_log WHERE log_id = ?")) {
                ps.setInt(1, logId);
                ps.executeUpdate();
            }
            if ("In Progress".equals(job.status)) DaoSupport.syncVehicleStatus(c, vehicleId, true);
            return true;
        });
    }

    // ── READ ─────────────────────────────────────────────────
    public List<MaintenanceLog> getAllLogs() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return query(SELECT + "ORDER BY m.log_id DESC");
    }

    public List<MaintenanceLog> getLogsByStatus(String status) throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return query(SELECT + "WHERE m.status = ? ORDER BY m.log_id DESC", status);
    }

    public List<MaintenanceLog> getLogsByVehicle(String vehicleId) throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return query(SELECT + "WHERE m.vehicle_id = ? ORDER BY m.log_id DESC", vehicleId);
    }

    public double getTotalMaintenanceCost() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps =
                     c.prepareStatement("SELECT COALESCE(SUM(cost),0) FROM maintenance_log");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getDouble(1) : 0;
        }
    }

    // ── helpers ──────────────────────────────────────────────
    private static final class Job {
        String status; LocalDate start, expectedEnd;
    }

    private Job lockJob(Connection c, int logId) throws SQLException, VRMSException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status, start_date, expected_end_date FROM maintenance_log WHERE log_id = ? FOR UPDATE")) {
            ps.setInt(1, logId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new VRMSException("Maintenance record not found.");
                Job j = new Job();
                j.status = rs.getString(1);
                j.start = rs.getDate(2).toLocalDate();
                j.expectedEnd = AvailabilityChecker.toLocal(rs.getDate(3));
                return j;
            }
        }
    }

    private void setStatus(Connection c, int logId, String status) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE maintenance_log SET status = ? WHERE log_id = ?")) {
            ps.setString(1, status);
            ps.setInt(2, logId);
            ps.executeUpdate();
        }
    }

    /** A job [start, end] (end null = open-ended) may not cover any Pending/Confirmed booking. */
    private void rejectIfBookingsInside(Connection c, String vehicleId, LocalDate start, LocalDate end)
            throws SQLException, VRMSException {
        StringBuilder sb = new StringBuilder();
        for (AvailabilityRules.BookedRange b : AvailabilityChecker.activeBookings(c, vehicleId, true)) {
            if (AvailabilityRules.maintenanceBlocks(b.from, b.to, start, end))
                sb.append("\n  - booking #").append(b.bookingId).append(": ").append(b.from).append(" to ").append(b.to);
        }
        if (sb.length() > 0)
            throw new VRMSException("This maintenance period overlaps existing bookings:" + sb +
                    "\nCancel those bookings first, or choose different dates" +
                    (end == null ? " (or give an expected end date)." : "."));
    }

    private List<MaintenanceLog> query(String sql, Object... params) throws SQLException {
        List<MaintenanceLog> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    MaintenanceLog m = new MaintenanceLog();
                    m.setLogId(rs.getInt("log_id"));
                    m.setVehicleId(rs.getString("vehicle_id"));
                    m.setVehicleName(rs.getString("vehicle_name"));
                    m.setMaintenanceType(rs.getString("maintenance_type"));
                    m.setDescription(rs.getString("description"));
                    m.setCost(rs.getDouble("cost"));
                    m.setStartDate(rs.getString("start_date"));
                    m.setExpectedEndDate(rs.getString("expected_end_date"));
                    m.setEndDate(rs.getString("end_date"));
                    m.setTechnician(rs.getString("technician"));
                    m.setStatus(rs.getString("status"));
                    m.setLoggedBy(rs.getString("logged_by_name"));
                    m.setLoggedAt(rs.getString("logged_at"));
                    list.add(m);
                }
            }
        }
        return list;
    }
}
