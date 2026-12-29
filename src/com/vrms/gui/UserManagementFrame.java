package com.vrms.gui;

import com.vrms.dao.UserDAO;
import com.vrms.model.User;
import com.vrms.util.PasswordUtil;
import com.vrms.util.SessionManager;
import com.vrms.util.VRMSException;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.util.List;

public class UserManagementFrame extends JFrame {

    private JTable table;
    private DefaultTableModel tableModel;
    private UserDAO userDAO;
    private List<User> users;

    private static final Color PRIMARY = new Color(30, 58, 138);
    private static final Color WHITE   = Color.WHITE;
    private static final Color BG      = Theme.PAGE_BG;

    public UserManagementFrame() {
        // ── ROLE-BASED ACCESS GUARD ─────────────────────────
        try {
            SessionManager.requireRole("ADMIN");
        } catch (VRMSException ex) {
            javax.swing.JOptionPane.showMessageDialog(null, ex.getMessage(),
                "Access Denied", javax.swing.JOptionPane.ERROR_MESSAGE);
            dispose();
            return;
        }
        // ────────────────────────────────────────────────────

        if (!SessionManager.isAdmin()) {
            JOptionPane.showMessageDialog(null, "Access Denied. Admin only.");
            dispose(); return;
        }
        userDAO = new UserDAO();
        setTitle("User Management (Admin)");
        setSize(850, 500);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        initUI();
        loadUsers();
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(PRIMARY);
        header.setPreferredSize(new Dimension(0,55));
        header.setBorder(new EmptyBorder(0,20,0,20));
        JLabel title = new JLabel("⚙️  User Management - Admin Panel");
        title.setFont(new Font("Segoe UI",Font.BOLD,16)); title.setForeground(WHITE);
        header.add(title, BorderLayout.WEST);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT,10,10));
        toolbar.setBackground(WHITE);
        toolbar.setBorder(new MatteBorder(0,0,1,0,new Color(226,232,240)));

        JButton btnAdd      = btn("➕ Add User",       new Color(5,150,105));
        JButton btnEdit     = btn("✏️ Edit User",      new Color(245,158,11));
        JButton btnDeact    = btn("🚫 Deactivate",     new Color(220,38,38));
        JButton btnChgPwd   = btn("🔑 Change Password",new Color(124,58,237));
        JButton btnRefresh  = btn("🔄 Refresh",        PRIMARY);

        toolbar.add(btnAdd); toolbar.add(btnEdit); toolbar.add(btnDeact);
        toolbar.add(btnChgPwd); toolbar.add(btnRefresh);

        String[] cols = {"ID","Username","Full Name","Email","Role","Active"};
        tableModel = new DefaultTableModel(cols,0){ public boolean isCellEditable(int r,int c){ return false; } };
        table = new JTable(tableModel);
        table.setRowHeight(28);
        table.setFont(new Font("Segoe UI",Font.PLAIN,12));
        table.getTableHeader().setFont(new Font("Segoe UI",Font.BOLD,12));
        table.getTableHeader().setBackground(PRIMARY);
        table.getTableHeader().setForeground(WHITE);
        table.setSelectionBackground(new Color(219,234,254));
        table.setGridColor(new Color(226,232,240));

        btnAdd.addActionListener(e -> addUser());
        btnEdit.addActionListener(e -> editUser());
        btnDeact.addActionListener(e -> deactivateUser());
        btnChgPwd.addActionListener(e -> changePassword());
        btnRefresh.addActionListener(e -> loadUsers());

        JPanel center = new JPanel(new BorderLayout());
        center.add(toolbar, BorderLayout.NORTH);
        center.add(new JScrollPane(table), BorderLayout.CENTER);

        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        setContentPane(root);
    }

    private void loadUsers() {
        try {
            tableModel.setRowCount(0);
            users = userDAO.getAllUsers();
            for (User u : users) {
                tableModel.addRow(new Object[]{
                    u.getId(), u.getUsername(), u.getFullName(),
                    u.getEmail(), u.getRole(), u.isActive() ? "✅ Active" : "❌ Inactive"
                });
            }
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, ex.getMessage()); }
    }

    private void addUser() {
        JTextField txtFull = field(); JTextField txtUser = field();
        JTextField txtEmail= field(); JPasswordField txtPwd = new JPasswordField();
        JComboBox<String> cmbRole = new JComboBox<>(new String[]{"STAFF","ADMIN"});
        styleF(txtPwd);

        Object[] fields = {
            "Full Name:", txtFull, "Username:", txtUser,
            "Email:", txtEmail, "Password:", txtPwd, "Role:", cmbRole
        };
        int result = JOptionPane.showConfirmDialog(this, fields, "Add New User", JOptionPane.OK_CANCEL_OPTION);
        if (result != JOptionPane.OK_OPTION) return;

        char[] pwd = txtPwd.getPassword();
        try {
            User u = new User();
            u.setFullName(txtFull.getText().trim());
            u.setUsername(txtUser.getText().trim());
            u.setEmail(txtEmail.getText().trim());
            u.setRole((String)cmbRole.getSelectedItem());
            userDAO.createUser(u, pwd);          // validates, hashes (BCrypt) and inserts
            JOptionPane.showMessageDialog(this, "User '" + u.getUsername() + "' added successfully.");
            loadUsers();
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot add user", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        } finally { PasswordUtil.wipe(pwd); }
    }

    private void editUser() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this,"Select a user."); return; }
        User u = users.get(row);

        JTextField txtFull  = field(); txtFull.setText(u.getFullName());
        JTextField txtEmail = field(); txtEmail.setText(u.getEmail());
        JComboBox<String> cmbRole = new JComboBox<>(new String[]{"STAFF","ADMIN","CUSTOMER"});
        cmbRole.setSelectedItem(u.getRole());

        Object[] fields = {"Full Name:", txtFull, "Email:", txtEmail, "Role:", cmbRole};
        int result = JOptionPane.showConfirmDialog(this, fields, "Edit User - " + u.getUsername(), JOptionPane.OK_CANCEL_OPTION);
        if (result != JOptionPane.OK_OPTION) return;

        try {
            u.setFullName(txtFull.getText().trim());
            u.setEmail(txtEmail.getText().trim());
            u.setRole((String)cmbRole.getSelectedItem());
            userDAO.updateUser(u);
            JOptionPane.showMessageDialog(this,"User updated.");
            loadUsers();
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot update user", JOptionPane.WARNING_MESSAGE);
            loadUsers();
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE); }
    }

    private void deactivateUser() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this,"Select a user."); return; }
        User u = users.get(row);
        if (u.getId() == SessionManager.getCurrentUser().getId()) {
            JOptionPane.showMessageDialog(this,"You cannot deactivate your own account!"); return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
            "Deactivate user '" + u.getUsername() + "'?\nThey will no longer be able to log in.", "Confirm", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm == JOptionPane.YES_OPTION) {
            try {
                userDAO.deactivateUser(u.getId());
                JOptionPane.showMessageDialog(this,"User deactivated.");
                loadUsers();
            } catch (VRMSException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot deactivate", JOptionPane.WARNING_MESSAGE);
            } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE); }
        }
    }

    private void changePassword() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this,"Select a user."); return; }
        User u = users.get(row);

        JPasswordField txtNew    = new JPasswordField(); styleF(txtNew);
        JPasswordField txtConfirm = new JPasswordField(); styleF(txtConfirm);
        Object[] fields = {"New Password:", txtNew, "Confirm Password:", txtConfirm};
        int result = JOptionPane.showConfirmDialog(this, fields, "Change Password - " + u.getUsername(), JOptionPane.OK_CANCEL_OPTION);
        if (result != JOptionPane.OK_OPTION) return;

        char[] np = txtNew.getPassword();
        char[] cp = txtConfirm.getPassword();
        try {
            if (!java.util.Arrays.equals(np, cp)) { JOptionPane.showMessageDialog(this,"Passwords do not match!"); return; }
            userDAO.adminResetPassword(u.getId(), np);
            JOptionPane.showMessageDialog(this,"Password changed successfully.");
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot change password", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        } finally { PasswordUtil.wipe(np); PasswordUtil.wipe(cp); }
    }

    private JTextField field() { JTextField f = new JTextField(20); styleF(f); return f; }
    private void styleF(JComponent f) { f.setFont(new Font("Segoe UI",Font.PLAIN,13)); f.setPreferredSize(new Dimension(200,32)); }
    private JButton btn(String t, Color bg) {
        JButton b = new JButton(t);
        b.setFont(new Font("Segoe UI",Font.BOLD,12)); b.setBackground(bg); b.setForeground(WHITE);
        b.setFocusPainted(false); b.setBorderPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(new EmptyBorder(6,12,6,12)); return b;
    }
}
