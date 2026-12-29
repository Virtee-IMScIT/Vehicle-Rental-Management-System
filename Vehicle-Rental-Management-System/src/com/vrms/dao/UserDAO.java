package com.vrms.dao;

import com.vrms.database.DBConnection;
import com.vrms.model.Customer;
import com.vrms.model.User;
import com.vrms.util.*;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * User accounts. Passwords are stored ONLY as BCrypt hashes.
 * Authorization is enforced here (not just in the GUI).
 */
public class UserDAO {

    private static final String COLS = "id, username, email, full_name, role, is_active";

    // ── LOGIN ────────────────────────────────────────────────
    /**
     * @return the user on success, or null for wrong username/password/inactive account
     *         (the same result for all three, so attackers learn nothing).
     * @throws AccessDeniedException when the account is temporarily locked after repeated failures
     */
    public User login(String username, char[] password) throws SQLException {
        if (username == null || username.trim().isEmpty() || password == null || password.length == 0)
            return null;
        String uname = username.trim();

        long wait = LoginThrottle.secondsLocked(uname);
        if (wait > 0)
            throw new AccessDeniedException("Too many failed attempts. Try again in " + wait + " seconds.");

        String sql = "SELECT id, username, password, email, full_name, role, is_active FROM users WHERE username = ?";
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, uname);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    PasswordUtil.verifyDummy(password);
                    LoginThrottle.recordFailure(uname);
                    return null;
                }
                boolean ok = PasswordUtil.verify(password, rs.getString("password"));
                boolean active = rs.getBoolean("is_active");
                if (!ok || !active) {
                    LoginThrottle.recordFailure(uname);
                    return null;
                }
                User u = new User(rs.getInt("id"), rs.getString("username"), rs.getString("email"),
                        rs.getString("full_name"), rs.getString("role"), true);
                LoginThrottle.recordSuccess(uname);
                try (PreparedStatement up = c.prepareStatement("UPDATE users SET last_login = NOW() WHERE id = ?")) {
                    up.setInt(1, u.getId());
                    up.executeUpdate();
                }
                return u;
            }
        }
    }

    // ── REGISTRATION ─────────────────────────────────────────
    /**
     * Public self-registration. Always creates a CUSTOMER account plus its customer
     * profile in ONE transaction (no orphan user rows if the profile insert fails).
     * @return the new user id
     */
    public int registerCustomer(User user, char[] password, Customer profile) throws SQLException, VRMSException {
        Validator.username(user.getUsername());
        Validator.fullName(user.getFullName());
        Validator.email(user.getEmail());
        PasswordUtil.validateNewPassword(password);
        Validator.phone(profile.getPhone());
        Validator.licenseNo(profile.getLicenseNo());
        Validator.maxLen(profile.getAddress(), 500, "Address");
        Validator.maxLen(profile.getIdProofNo(), 30, "ID proof number");
        String hash = PasswordUtil.hash(password);

        return DaoSupport.inTransaction(c -> {
            if (exists(c, "SELECT 1 FROM users WHERE username = ?", user.getUsername().trim()))
                throw new VRMSException("Username '" + user.getUsername().trim() + "' is already taken.");
            if (exists(c, "SELECT 1 FROM users WHERE email = ?", user.getEmail().trim())
                    || exists(c, "SELECT 1 FROM customers WHERE email = ?", user.getEmail().trim()))
                throw new VRMSException("This email address is already registered.");
            if (exists(c, "SELECT 1 FROM customers WHERE license_no = ?", profile.getLicenseNo().trim()))
                throw new VRMSException("This driving licence number is already registered.");

            int userId;
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO users (username, password, email, full_name, role) VALUES (?,?,?,?, 'CUSTOMER')",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, user.getUsername().trim());
                ps.setString(2, hash);
                ps.setString(3, user.getEmail().trim());
                ps.setString(4, user.getFullName().trim());
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) {
                    if (!k.next()) throw new SQLException("Could not create the account.");
                    userId = k.getInt(1);
                }
            } catch (SQLException e) {
                if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("Username or email is already registered.");
                throw e;
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO customers (full_name, email, phone, address, license_no, id_proof_type, id_proof_no, user_id) " +
                    "VALUES (?,?,?,?,?,?,?,?)")) {
                ps.setString(1, user.getFullName().trim());
                ps.setString(2, user.getEmail().trim());
                ps.setString(3, profile.getPhone().trim());
                ps.setString(4, profile.getAddress());
                ps.setString(5, profile.getLicenseNo().trim());
                ps.setString(6, profile.getIdProofType());
                ps.setString(7, profile.getIdProofNo());
                ps.setInt(8, userId);
                ps.executeUpdate();
            } catch (SQLException e) {
                if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("Email or licence number is already registered.");
                throw e;
            }
            return userId;
        });
    }

    /** ADMIN only: create an ADMIN / STAFF / CUSTOMER login (no customer profile is created). */
    public int createUser(User user, char[] password) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN");
        Validator.username(user.getUsername());
        Validator.fullName(user.getFullName());
        Validator.email(user.getEmail());
        Validator.oneOf(user.getRole(), "Role", "ADMIN", "STAFF", "CUSTOMER");
        PasswordUtil.validateNewPassword(password);
        String hash = PasswordUtil.hash(password);
        return DaoSupport.inTransaction(c -> {
            if (exists(c, "SELECT 1 FROM users WHERE username = ?", user.getUsername().trim()))
                throw new VRMSException("Username '" + user.getUsername().trim() + "' already exists.");
            if (exists(c, "SELECT 1 FROM users WHERE email = ?", user.getEmail().trim()))
                throw new VRMSException("Email '" + user.getEmail().trim() + "' is already used by another account.");
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO users (username, password, email, full_name, role) VALUES (?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, user.getUsername().trim());
                ps.setString(2, hash);
                ps.setString(3, user.getEmail().trim());
                ps.setString(4, user.getFullName().trim());
                ps.setString(5, user.getRole());
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) { return k.next() ? k.getInt(1) : 0; }
            } catch (SQLException e) {
                if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("Username or email already exists.");
                throw e;
            }
        });
    }

    // ── READ ─────────────────────────────────────────────────
    public List<User> getAllUsers() throws SQLException {
        SessionManager.requireRoleOrDeny("ADMIN");
        List<User> list = new ArrayList<>();
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT " + COLS + " FROM users ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(map(rs));
        }
        return list;
    }

    /** Registration pre-checks (no login needed). */
    public boolean usernameExists(String username) throws SQLException {
        try (Connection c = DBConnection.getConnection()) {
            return exists(c, "SELECT 1 FROM users WHERE username = ?", username == null ? "" : username.trim());
        }
    }

    public boolean emailExists(String email) throws SQLException {
        try (Connection c = DBConnection.getConnection()) {
            String e = email == null ? "" : email.trim();
            return exists(c, "SELECT 1 FROM users WHERE email = ?", e)
                || exists(c, "SELECT 1 FROM customers WHERE email = ?", e);
        }
    }

    // ── UPDATE ───────────────────────────────────────────────
    /** ADMIN only. Cannot change your own role; at least one active ADMIN must remain. */
    public void updateUser(User u) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN");
        Validator.fullName(u.getFullName());
        Validator.email(u.getEmail());
        Validator.oneOf(u.getRole(), "Role", "ADMIN", "STAFF", "CUSTOMER");
        DaoSupport.inTransaction(c -> {
            String oldRole = null;
            try (PreparedStatement ps = c.prepareStatement("SELECT role FROM users WHERE id = ? FOR UPDATE")) {
                ps.setInt(1, u.getId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("User not found.");
                    oldRole = rs.getString(1);
                }
            }
            if (!oldRole.equals(u.getRole())) {
                if (u.getId() == SessionManager.getCurrentUser().getId())
                    throw new VRMSException("You cannot change your own role.");
                if ("ADMIN".equals(oldRole) && activeAdminCountExcluding(c, u.getId()) == 0)
                    throw new VRMSException("At least one active ADMIN account must remain.");
            }
            if (exists(c, "SELECT 1 FROM users WHERE email = ? AND id <> ?", u.getEmail().trim(), u.getId()))
                throw new VRMSException("Email is already used by another account.");
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE users SET email = ?, full_name = ?, role = ? WHERE id = ?")) {
                ps.setString(1, u.getEmail().trim());
                ps.setString(2, u.getFullName().trim());
                ps.setString(3, u.getRole());
                ps.setInt(4, u.getId());
                ps.executeUpdate();
            } catch (SQLException e) {
                if (DaoSupport.isDuplicateKey(e)) throw new VRMSException("Email is already used by another account.");
                throw e;
            }
            return null;
        });
    }

    /** ADMIN only. Cannot deactivate yourself or the last active ADMIN. */
    public void deactivateUser(int userId) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN");
        if (userId == SessionManager.getCurrentUser().getId())
            throw new VRMSException("You cannot deactivate your own account.");
        DaoSupport.inTransaction(c -> {
            String role;
            try (PreparedStatement ps = c.prepareStatement("SELECT role FROM users WHERE id = ? FOR UPDATE")) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new VRMSException("User not found.");
                    role = rs.getString(1);
                }
            }
            if ("ADMIN".equals(role) && activeAdminCountExcluding(c, userId) == 0)
                throw new VRMSException("At least one active ADMIN account must remain.");
            try (PreparedStatement ps = c.prepareStatement("UPDATE users SET is_active = FALSE WHERE id = ?")) {
                ps.setInt(1, userId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** ADMIN only: set a new password for any user. */
    public void adminResetPassword(int userId, char[] newPassword) throws SQLException, VRMSException {
        SessionManager.requireRoleOrDeny("ADMIN");
        PasswordUtil.validateNewPassword(newPassword);
        updatePassword(userId, PasswordUtil.hash(newPassword));
    }

    /** Any logged-in user changes THEIR OWN password; the current password must be supplied. */
    public void changeOwnPassword(char[] currentPassword, char[] newPassword) throws SQLException, VRMSException {
        int uid = SessionManager.requireUserId();
        PasswordUtil.validateNewPassword(newPassword);
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT password FROM users WHERE id = ?")) {
            ps.setInt(1, uid);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || !PasswordUtil.verify(currentPassword, rs.getString(1)))
                    throw new VRMSException("Current password is incorrect.");
            }
        }
        updatePassword(uid, PasswordUtil.hash(newPassword));
    }

    // ── helpers ──────────────────────────────────────────────
    private void updatePassword(int userId, String hash) throws SQLException, VRMSException {
        try (Connection c = DBConnection.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE users SET password = ? WHERE id = ?")) {
            ps.setString(1, hash);
            ps.setInt(2, userId);
            if (ps.executeUpdate() == 0) throw new VRMSException("User not found.");
        }
    }

    private int activeAdminCountExcluding(Connection c, int excludeId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND is_active = TRUE AND id <> ?")) {
            ps.setInt(1, excludeId);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getInt(1); }
        }
    }

    static boolean exists(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    private User map(ResultSet rs) throws SQLException {
        return new User(rs.getInt("id"), rs.getString("username"), rs.getString("email"),
                rs.getString("full_name"), rs.getString("role"), rs.getBoolean("is_active"));
    }
}
