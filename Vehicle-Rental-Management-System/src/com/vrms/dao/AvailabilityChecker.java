package com.vrms.dao;

import com.vrms.util.AvailabilityRules;
import com.vrms.util.AvailabilityRules.BookedRange;
import com.vrms.util.AvailabilityRules.MaintenanceWindow;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads a vehicle's booking and maintenance dates from the database and lets the pure
 * {@link AvailabilityRules#conflict} decide whether the vehicle is free for a period.
 * The global vehicle status is only used to detect a vehicle an admin took out of service by hand
 * (status Maintenance without any job In Progress).
 *
 * With lock = true every read is a locking read (SELECT ... FOR UPDATE), which sees the newest COMMITTED data
 * even inside a REPEATABLE READ transaction. That matters: a plain read could use an older snapshot and miss a
 * booking another customer committed while we were waiting for the vehicle lock.
 * (booking_days' primary key is the final database-level guarantee for booking-vs-booking overlaps.)
 */
final class AvailabilityChecker {

    private AvailabilityChecker() {}

    /** @return null if the vehicle is free for [from, to), otherwise a user-readable reason. */
    static String conflict(Connection c, String vehicleId, LocalDate from, LocalDate to, boolean lock) throws SQLException {
        String suffix = lock ? " FOR UPDATE" : "";

        String availability = null;
        try (PreparedStatement ps = c.prepareStatement("SELECT availability FROM vehicles WHERE vehicle_id = ?" + suffix)) {
            ps.setString(1, vehicleId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) availability = rs.getString(1); }
        }
        if (availability == null) return "Vehicle not found.";

        boolean jobInProgress;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM maintenance_log WHERE vehicle_id = ? AND status = 'In Progress'" + suffix)) {
            ps.setString(1, vehicleId);
            try (ResultSet rs = ps.executeQuery()) { jobInProgress = rs.next(); }
        }
        boolean manuallyOutOfService = "Maintenance".equals(availability) && !jobInProgress;

        List<MaintenanceWindow> windows = new ArrayList<>();
        LocalDate today = LocalDate.now();
        // Only OPEN jobs block bookings. A Completed job no longer does: the vehicle is back, and bookings can never
        // start in the past, so a finished job cannot overlap any bookable date.
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status, start_date, end_date, expected_end_date FROM maintenance_log " +
                "WHERE vehicle_id = ? AND status IN ('Scheduled','In Progress')" + suffix)) {
            ps.setString(1, vehicleId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDate end = AvailabilityRules.maintenanceEnd(rs.getString("status"),
                            toLocal(rs.getDate("end_date")), toLocal(rs.getDate("expected_end_date")), today);
                    windows.add(new MaintenanceWindow(rs.getDate("start_date").toLocalDate(), end));
                }
            }
        }
        return AvailabilityRules.conflict(manuallyOutOfService, activeBookings(c, vehicleId, lock), windows, from, to);
    }

    /** Pending/Confirmed bookings of one vehicle. */
    static List<BookedRange> activeBookings(Connection c, String vehicleId, boolean lock) throws SQLException {
        List<BookedRange> list = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT booking_id, from_date, to_date FROM bookings WHERE vehicle_id = ? " +
                "AND status IN ('Pending','Confirmed')" + (lock ? " FOR UPDATE" : ""))) {
            ps.setString(1, vehicleId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next())
                    list.add(new BookedRange(rs.getInt(1), rs.getDate(2).toLocalDate(), rs.getDate(3).toLocalDate()));
            }
        }
        return list;
    }

    static LocalDate toLocal(Date d) { return d == null ? null : d.toLocalDate(); }
}
