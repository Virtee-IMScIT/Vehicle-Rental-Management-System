package com.vrms.dao;

import com.vrms.database.DBConnection;
import com.vrms.model.Vehicle;
import com.vrms.util.*;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Vehicles. Reading is allowed for every logged-in user (customers browse the fleet);
 * add / edit / delete is ADMIN only. Availability changes caused by bookings and
 * maintenance are made inside BookingDAO / MaintenanceDAO transactions.
 */
public class VehicleDAO {

    /** One vehicle together with whether it can be booked for a given period, and why not. */
    public static final class VehicleAvailability {
        public final Vehicle vehicle;
        public final boolean bookable;
        /** null when bookable, otherwise a short reason (already reserved / maintenance / out of service). */
        public final String note;
        VehicleAvailability(Vehicle v, boolean bookable, String note) { this.vehicle = v; this.bookable = bookable; this.note = note; }
    }

    private static final String COLS =
            "vehicle_id, vehicle_name, vehicle_type, brand, model, year, color, rent_per_day, availability, " +
            "fuel_type, seats, description, added_date";

    // ── READ ─────────────────────────────────────────────────
    public List<Vehicle> getAllVehicles() throws SQLException {
        SessionManager.requireUserId();
        return query("SELECT " + COLS + " FROM vehicles ORDER BY vehicle_id");
    }

    /** Vehicles that are physically available right now (status 'Available'). For future dates use getVehicleAvailability. */
    public List<Vehicle> getAvailableVehicles() throws SQLException {
        SessionManager.requireUserId();
        return query("SELECT " + COLS + " FROM vehicles WHERE availability = 'Available' ORDER BY vehicle_id");
    }

    /** Available vehicles of one type (used by the booking screens). */
    public List<Vehicle> getVehiclesByType(String type) throws SQLException {
        SessionManager.requireUserId();
        return query("SELECT " + COLS + " FROM vehicles WHERE vehicle_type = ? AND availability = 'Available' " +
                "ORDER BY vehicle_id", type);
    }

    /** All vehicles of one type, whatever their availability (used by the admin vehicle list). */
    public List<Vehicle> getAllVehiclesByType(String type) throws SQLException {
        SessionManager.requireUserId();
        return query("SELECT " + COLS + " FROM vehicles WHERE vehicle_type = ? ORDER BY vehicle_id", type);
    }

    /**
     * Availability of EVERY vehicle for the period [fromDate, toDate) (return date exclusive), decided from the real
     * booking and maintenance dates - a vehicle that is out on rent today can still be bookable for later dates.
     * For display only: BookingDAO.createBooking re-checks under lock and the database enforces the final rule.
     */
    public List<VehicleAvailability> getVehicleAvailability(String fromDate, String toDate) throws SQLException, VRMSException {
        SessionManager.requireUserId();
        LocalDate from = Validator.date(fromDate, "From date");
        LocalDate to   = Validator.date(toDate, "To date");
        if (!to.isAfter(from)) throw new VRMSException("The return date must be after the pickup date.");
        List<Vehicle> all = query("SELECT " + COLS + " FROM vehicles ORDER BY vehicle_id");
        List<VehicleAvailability> result = new ArrayList<>();
        try (Connection c = DBConnection.getConnection()) {
            for (Vehicle v : all) {
                String conflict = AvailabilityChecker.conflict(c, v.getVehicleId(), from, to, false);
                result.add(new VehicleAvailability(v, conflict == null, conflict));
            }
        }
        return result;
    }

    /** @return null if the vehicle is free for [from, to), otherwise the reason (for the booking dialogs). */
    public String checkAvailability(String vehicleId, LocalDate from, LocalDate to) throws SQLException {
        SessionManager.requireUserId();
        try (Connection c = DBConnection.getConnection()) {
            return AvailabilityChecker.conflict(c, vehicleId, from, to, false);
        }
    }

    public Vehicle getVehicleById(String id) throws SQLException {
        SessionManager.requireUserId();
        List<Vehicle> l = query("SELECT " + COLS + " FROM vehicles WHERE vehicle_id = ?", id);
        return l.isEmpty() ? null : l.get(0);
    }

    public boolean vehicleIdExists(String id) throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN");
        try (Connection c = DBConnection.getConnection()) {
            return UserDAO.exists(c, "SELECT 1 FROM vehicles WHERE vehicle_id = ?", id == null ? "" : id.trim());
        }
    }

    // ── CREATE / UPDATE / DELETE (ADMIN) ─────────────────────
    public boolean addVehicle(Vehicle v) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN");
        validate(v, true);
        String sql = "INSERT INTO vehicles (vehicle_id, vehicle_name, vehicle_type, brand, model, year, color, " +
                "rent_per_day, availability, fuel_type, seats, description) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, v.getVehicleId().trim());
            ps.setString(2, v.getVehicleName().trim());
            ps.setString(3, v.getVehicleType());
            ps.setString(4, v.getBrand().trim());
            ps.setString(5, v.getModel().trim());
            ps.setInt(6, v.getYear());
            ps.setString(7, v.getColor());
            ps.setDouble(8, v.getRentPerDay());
            ps.setString(9, "Available");           // new vehicles always start Available
            ps.setString(10, v.getFuelType());
            ps.setInt(11, v.getSeats());
            ps.setString(12, v.getDescription());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("Vehicle ID '" + v.getVehicleId().trim() + "' already exists.");
            throw e;
        }
    }

    /**
     * Updates descriptive fields and rent. The availability value is only honoured for the
     * safe manual transitions (Available <-> Maintenance when no booking/maintenance job
     * depends on it); a Rented vehicle's status is controlled by its booking.
     */
    public boolean updateVehicle(Vehicle v) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN");
        validate(v, false);
        return DaoSupport.inTransaction(c -> {
            String current;
            try (PreparedStatement ps = c.prepareStatement("SELECT availability FROM vehicles WHERE vehicle_id = ? FOR UPDATE")) {
                ps.setString(1, v.getVehicleId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("Vehicle not found.");
                    current = rs.getString(1);
                }
            }
            String wanted = v.getAvailability() == null ? current : v.getAvailability();
            if (!wanted.equals(current)) {
                if ("Rented".equals(current))
                    throw new VRMSException("This vehicle is rented. Complete or cancel its booking to change the status.");
                if ("Rented".equals(wanted))
                    throw new VRMSException("A vehicle becomes 'Rented' only through a booking.");
                if ("Maintenance".equals(current) &&
                        UserDAO.exists(c, "SELECT 1 FROM maintenance_log WHERE vehicle_id = ? AND status = 'In Progress'", v.getVehicleId()))
                    throw new VRMSException("A maintenance job is In Progress. Complete it from the Maintenance screen.");
                if ("Maintenance".equals(wanted)) {
                    for (AvailabilityRules.BookedRange slot : AvailabilityChecker.activeBookings(c, v.getVehicleId(), true))
                        if (slot.to.isAfter(LocalDate.now()))
                            throw new VRMSException("This vehicle has upcoming bookings (e.g. booking #" + slot.bookingId + "). " +
                                    "Cancel them first, or log a maintenance job for a free period on the Maintenance screen.");
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE vehicles SET vehicle_name=?, vehicle_type=?, brand=?, model=?, year=?, color=?, " +
                    "rent_per_day=?, availability=?, fuel_type=?, seats=?, description=? WHERE vehicle_id=?")) {
                ps.setString(1, v.getVehicleName().trim());
                ps.setString(2, v.getVehicleType());
                ps.setString(3, v.getBrand().trim());
                ps.setString(4, v.getModel().trim());
                ps.setInt(5, v.getYear());
                ps.setString(6, v.getColor());
                ps.setDouble(7, v.getRentPerDay());
                ps.setString(8, wanted);
                ps.setString(9, v.getFuelType());
                ps.setInt(10, v.getSeats());
                ps.setString(11, v.getDescription());
                ps.setString(12, v.getVehicleId());
                return ps.executeUpdate() > 0;
            }
        });
    }

    /** Refused if the vehicle has any booking or maintenance history (keeps records consistent). */
    public boolean deleteVehicle(String vehicleId) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN");
        return DaoSupport.inTransaction(c -> {
            if (UserDAO.exists(c, "SELECT 1 FROM bookings WHERE vehicle_id = ?", vehicleId))
                throw new VRMSException("This vehicle has booking history and cannot be deleted.\n" +
                        "Set it to 'Maintenance' to take it out of service instead.");
            if (UserDAO.exists(c, "SELECT 1 FROM maintenance_log WHERE vehicle_id = ?", vehicleId))
                throw new VRMSException("This vehicle has maintenance history and cannot be deleted.");
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM vehicles WHERE vehicle_id = ?")) {
                ps.setString(1, vehicleId);
                return ps.executeUpdate() > 0;
            } catch (SQLException e) {
                if (DaoSupport.isForeignKey(e)) throw new VRMSException("This vehicle is referenced by other records and cannot be deleted.");
                throw e;
            }
        });
    }

    // ── helpers ──────────────────────────────────────────────
    private void validate(Vehicle v, boolean isNew) throws VRMSException {
        if (isNew) Validator.vehicleId(v.getVehicleId());
        Validator.notEmpty(v.getVehicleName(), "Vehicle name");
        Validator.maxLen(v.getVehicleName(), 100, "Vehicle name");
        Validator.oneOf(v.getVehicleType(), "Vehicle type", "Car", "Bike", "SUV", "Van", "Truck");
        Validator.notEmpty(v.getBrand(), "Brand");
        Validator.maxLen(v.getBrand(), 50, "Brand");
        Validator.notEmpty(v.getModel(), "Model");
        Validator.maxLen(v.getModel(), 50, "Model");
        if (v.getYear() < 1980 || v.getYear() > java.time.Year.now().getValue() + 1)
            throw new VRMSException("Year must be between 1980 and " + (java.time.Year.now().getValue() + 1) + ".");
        Validator.maxLen(v.getColor(), 30, "Colour");
        Validator.positiveAmount(v.getRentPerDay(), "Rent per day");
        Validator.oneOf(v.getFuelType(), "Fuel type", "Petrol", "Diesel", "Electric", "CNG");
        if (v.getSeats() < 1 || v.getSeats() > 60) throw new VRMSException("Seats must be between 1 and 60.");
        if (!isNew) Validator.oneOf(v.getAvailability(), "Availability", "Available", "Rented", "Maintenance");
    }

    private List<Vehicle> query(String sql, Object... params) throws SQLException {
        List<Vehicle> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    private Vehicle map(ResultSet rs) throws SQLException {
        Vehicle v = new Vehicle();
        v.setVehicleId(rs.getString("vehicle_id"));
        v.setVehicleName(rs.getString("vehicle_name"));
        v.setVehicleType(rs.getString("vehicle_type"));
        v.setBrand(rs.getString("brand"));
        v.setModel(rs.getString("model"));
        v.setYear(rs.getInt("year"));
        v.setColor(rs.getString("color"));
        v.setRentPerDay(rs.getDouble("rent_per_day"));
        v.setAvailability(rs.getString("availability"));
        v.setFuelType(rs.getString("fuel_type"));
        v.setSeats(rs.getInt("seats"));
        v.setDescription(rs.getString("description"));
        v.setAddedDate(rs.getString("added_date"));
        return v;
    }
}
