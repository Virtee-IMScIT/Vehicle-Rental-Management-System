package com.vrms.dao;

import com.vrms.database.DBConnection;
import com.vrms.model.Customer;
import com.vrms.util.*;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Customer records.
 *   ADMIN          : full access
 *   STAFF          : read-only (list / search / view)
 *   CUSTOMER       : only their OWN profile (checked here, by user id - not by GUI)
 */
public class CustomerDAO {

    private static final String COLS =
            "customer_id, full_name, email, phone, address, license_no, id_proof_type, id_proof_no, " +
            "registered_date, user_id, is_active";

    // ── CREATE ───────────────────────────────────────────────
    /** ADMIN adds a customer record that has no login account. */
    public boolean addCustomer(Customer c) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN");
        validate(c);
        return DaoSupport.inTransaction(conn -> {
            checkUnique(conn, c, 0);
            try {
                return insert(conn, c, null) > 0;
            } catch (SQLException e) {
                if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("Email or licence number is already registered.");
                throw e;
            }
        });
    }

    /**
     * Creates the customer profile for a login account (first-time profile setup).
     * A CUSTOMER may only create a profile for THEIR OWN user id.
     */
    public boolean addCustomerWithUserId(Customer c, int userId) throws SQLException, VRMSException {
        int me = SessionManager.requireUserId();
        if (userId != me && !SessionManager.isAdmin())
            throw new AccessDeniedException("You can only create a profile for your own account.");
        validate(c);
        return DaoSupport.inTransaction(conn -> {
            if (DaoSupport.currentCustomerId(conn, userId) != 0)
                throw new VRMSException("A customer profile already exists for this account.");
            checkUnique(conn, c, 0);
            try {
                return insert(conn, c, userId) > 0;
            } catch (SQLException e) {
                if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("Email or licence number is already registered.");
                throw e;
            }
        });
    }

    // ── READ ─────────────────────────────────────────────────
    public List<Customer> getAllCustomers() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        return query("SELECT " + COLS + " FROM customers WHERE is_active = TRUE ORDER BY customer_id");
    }

    public List<Customer> searchCustomers(String keyword) throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN", "STAFF");
        String like = DaoSupport.likePattern(keyword);
        return query("SELECT " + COLS + " FROM customers WHERE is_active = TRUE AND " +
                "(full_name LIKE ? ESCAPE '\\\\' OR email LIKE ? ESCAPE '\\\\' OR phone LIKE ? ESCAPE '\\\\' " +
                "OR license_no LIKE ? ESCAPE '\\\\') ORDER BY customer_id", like, like, like, like);
    }

    /** ADMIN/STAFF: any customer. CUSTOMER: only their own record. */
    public Customer getCustomerById(int id) throws SQLException {
        int uid = SessionManager.requireUserId();
        try (Connection conn = DBConnection.getConnection()) {
            if (SessionManager.isCustomer() && DaoSupport.currentCustomerId(conn, uid) != id)
                throw new AccessDeniedException("You can only view your own customer record.");
        }
        List<Customer> l = query("SELECT " + COLS + " FROM customers WHERE customer_id = ?", id);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Own profile for the logged-in user (ADMIN/STAFF may look up anyone). */
    public Customer getCustomerByUserId(int userId) throws SQLException {
        int me = SessionManager.requireUserId();
        if (userId != me && !SessionManager.hasRole("ADMIN", "STAFF"))
            throw new AccessDeniedException("You can only view your own customer record.");
        List<Customer> l = query("SELECT " + COLS + " FROM customers WHERE user_id = ? AND is_active = TRUE", userId);
        return l.isEmpty() ? null : l.get(0);
    }

    public boolean licenseExists(String licenseNo) throws SQLException {
        SessionManager.requireUserId();
        try (Connection c = DBConnection.getConnection()) {
            return UserDAO.exists(c, "SELECT 1 FROM customers WHERE license_no = ?",
                    licenseNo == null ? "" : licenseNo.trim());
        }
    }

    // ── UPDATE ───────────────────────────────────────────────
    /** ADMIN: any customer. CUSTOMER: only their own profile. Keeps users.email/full_name in sync. */
    public boolean updateCustomer(Customer c) throws SQLException, VRMSException {
        int uid = SessionManager.requireUserId();
        if (!SessionManager.hasRole("ADMIN", "CUSTOMER"))
            throw new AccessDeniedException("You are not allowed to edit customers.");
        validate(c);
        return DaoSupport.inTransaction(conn -> {
            if (SessionManager.isCustomer() && DaoSupport.currentCustomerId(conn, uid) != c.getCustomerId())
                throw new AccessDeniedException("You can only edit your own profile.");
            checkUnique(conn, c, c.getCustomerId());

            Integer linkedUser = null;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT user_id FROM customers WHERE customer_id = ? FOR UPDATE")) {
                ps.setInt(1, c.getCustomerId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("Customer not found.");
                    int u = rs.getInt(1);
                    linkedUser = rs.wasNull() ? null : u;
                }
            }
            int n;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE customers SET full_name=?, email=?, phone=?, address=?, license_no=?, " +
                    "id_proof_type=?, id_proof_no=? WHERE customer_id=?")) {
                ps.setString(1, c.getFullName().trim());
                ps.setString(2, c.getEmail().trim());
                ps.setString(3, c.getPhone().trim());
                ps.setString(4, c.getAddress());
                ps.setString(5, c.getLicenseNo().trim());
                ps.setString(6, c.getIdProofType());
                ps.setString(7, c.getIdProofNo());
                ps.setInt(8, c.getCustomerId());
                n = ps.executeUpdate();
            } catch (SQLException e) {
                if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("Email or licence number is already used by another customer.");
                throw e;
            }
            if (linkedUser != null) {
                if (UserDAO.exists(conn, "SELECT 1 FROM users WHERE email = ? AND id <> ?", c.getEmail().trim(), linkedUser))
                    throw new VRMSException("Email is already used by another account.");
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE users SET email = ?, full_name = ? WHERE id = ?")) {
                    ps.setString(1, c.getEmail().trim());
                    ps.setString(2, c.getFullName().trim());
                    ps.setInt(3, linkedUser);
                    ps.executeUpdate();
                }
            }
            return n > 0;
        });
    }

    // ── DELETE (soft) ────────────────────────────────────────
    /**
     * ADMIN only. Soft delete: the record is hidden and the linked login disabled,
     * so booking/payment history stays intact. Refused while the customer has
     * Pending/Confirmed bookings.
     */
    public boolean deleteCustomer(int customerId) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN");
        return DaoSupport.inTransaction(conn -> {
            if (UserDAO.exists(conn,
                    "SELECT 1 FROM bookings WHERE customer_id = ? AND status IN ('Pending','Confirmed')", customerId))
                throw new VRMSException("This customer has active bookings. Complete or cancel them first.");
            Integer linkedUser = null;
            try (PreparedStatement ps = conn.prepareStatement("SELECT user_id FROM customers WHERE customer_id = ?")) {
                ps.setInt(1, customerId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("Customer not found.");
                    int u = rs.getInt(1);
                    linkedUser = rs.wasNull() ? null : u;
                }
            }
            try (PreparedStatement ps = conn.prepareStatement("UPDATE customers SET is_active = FALSE WHERE customer_id = ?")) {
                ps.setInt(1, customerId);
                ps.executeUpdate();
            }
            if (linkedUser != null) {
                try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET is_active = FALSE WHERE id = ?")) {
                    ps.setInt(1, linkedUser);
                    ps.executeUpdate();
                }
            }
            return true;
        });
    }

    // ── helpers ──────────────────────────────────────────────
    private void validate(Customer c) throws VRMSException {
        Validator.fullName(c.getFullName());
        Validator.email(c.getEmail());
        Validator.phone(c.getPhone());
        Validator.licenseNo(c.getLicenseNo());
        Validator.maxLen(c.getAddress(), 500, "Address");
        Validator.maxLen(c.getIdProofType(), 30, "ID proof type");
        Validator.maxLen(c.getIdProofNo(), 30, "ID proof number");
    }

    /** Friendly duplicate messages (the UNIQUE constraints are the real guarantee). */
    private void checkUnique(Connection conn, Customer c, int ownId) throws SQLException, VRMSException {
        if (UserDAO.exists(conn, "SELECT 1 FROM customers WHERE license_no = ? AND customer_id <> ?",
                c.getLicenseNo().trim(), ownId))
            throw new VRMSException("This driving licence number is already registered.");
        if (UserDAO.exists(conn, "SELECT 1 FROM customers WHERE email = ? AND customer_id <> ?",
                c.getEmail().trim(), ownId))
            throw new VRMSException("This email is already registered to another customer.");
    }

    private int insert(Connection conn, Customer c, Integer userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO customers (full_name, email, phone, address, license_no, id_proof_type, id_proof_no, user_id) " +
                "VALUES (?,?,?,?,?,?,?,?)")) {
            ps.setString(1, c.getFullName().trim());
            ps.setString(2, c.getEmail().trim());
            ps.setString(3, c.getPhone().trim());
            ps.setString(4, c.getAddress());
            ps.setString(5, c.getLicenseNo().trim());
            ps.setString(6, c.getIdProofType());
            ps.setString(7, c.getIdProofNo());
            if (userId == null) ps.setNull(8, Types.INTEGER); else ps.setInt(8, userId);
            return ps.executeUpdate();
        }
    }

    private List<Customer> query(String sql, Object... params) throws SQLException {
        List<Customer> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    private Customer map(ResultSet rs) throws SQLException {
        Customer c = new Customer();
        c.setCustomerId(rs.getInt("customer_id"));
        c.setFullName(rs.getString("full_name"));
        c.setEmail(rs.getString("email"));
        c.setPhone(rs.getString("phone"));
        c.setAddress(rs.getString("address"));
        c.setLicenseNo(rs.getString("license_no"));
        c.setIdProofType(rs.getString("id_proof_type"));
        c.setIdProofNo(rs.getString("id_proof_no"));
        c.setRegisteredDate(rs.getString("registered_date"));
        c.setUserId(rs.getInt("user_id"));
        c.setActive(rs.getBoolean("is_active"));
        return c;
    }
}
