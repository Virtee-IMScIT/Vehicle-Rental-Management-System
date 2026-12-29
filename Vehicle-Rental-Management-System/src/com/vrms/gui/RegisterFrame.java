package com.vrms.gui;

import com.vrms.dao.CustomerDAO;
import com.vrms.dao.UserDAO;
import com.vrms.model.Customer;
import com.vrms.model.User;
import com.vrms.util.PasswordUtil;
import com.vrms.util.SessionManager;
import com.vrms.util.VRMSException;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import com.vrms.database.DBConnection;

public class RegisterFrame extends JFrame {

    private JTextField txtFullName, txtUsername, txtEmail, txtPhone, txtLicense, txtAddress, txtIdNo;
    private JPasswordField txtPassword, txtConfirmPassword;
    private JComboBox<String> cmbIdType;
    private UserDAO userDAO;
    private CustomerDAO customerDAO;

    private static final Color PRIMARY = new Color(30, 58, 138);
    private static final Color ACCENT  = new Color(5, 150, 105);
    private static final Color WHITE   = Color.WHITE;

    public RegisterFrame() {
        userDAO     = new UserDAO();
        customerDAO = new CustomerDAO();
        setTitle("Register as Customer");
        setSize(500, 680);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        setMinimumSize(new Dimension(480, 560));
        setResizable(true);
        initComponents();
    }

    private void initComponents() {
        JPanel main = new JPanel(new BorderLayout());

        // Header
        JPanel header = new JPanel();
        header.setBackground(PRIMARY);
        header.setPreferredSize(new Dimension(500, 90));
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBorder(new EmptyBorder(15, 20, 15, 20));
        JLabel title = new JLabel("Register as Customer", SwingConstants.CENTER);
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(WHITE);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel sub = new JLabel("Fill all details to create your account", SwingConstants.CENTER);
        sub.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        sub.setForeground(new Color(196, 213, 240));
        sub.setAlignmentX(Component.CENTER_ALIGNMENT);
        header.add(title); header.add(Box.createVerticalStrut(5)); header.add(sub);

        // Form
        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(WHITE);
        form.setBorder(new EmptyBorder(18, 30, 18, 30));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(4, 0, 4, 0);
        gbc.gridx = 0; gbc.weightx = 1;
        int row = 0;

        // Section: Account
        gbc.gridy = row++; form.add(sectionLabel("-- Account Info --"), gbc);
        gbc.gridy = row++; form.add(lbl("Full Name *"), gbc);
        gbc.gridy = row++; txtFullName = fld(); form.add(txtFullName, gbc);
        gbc.gridy = row++; form.add(lbl("Username *"), gbc);
        gbc.gridy = row++; txtUsername = fld(); form.add(txtUsername, gbc);
        gbc.gridy = row++; form.add(lbl("Email *"), gbc);
        gbc.gridy = row++; txtEmail = fld(); form.add(txtEmail, gbc);
        gbc.gridy = row++; form.add(lbl("Password * (min 8 chars, letters + digits)"), gbc);
        gbc.gridy = row++; txtPassword = new JPasswordField(); styleF(txtPassword); form.add(txtPassword, gbc);
        gbc.gridy = row++; form.add(lbl("Confirm Password *"), gbc);
        gbc.gridy = row++; txtConfirmPassword = new JPasswordField(); styleF(txtConfirmPassword); form.add(txtConfirmPassword, gbc);

        // Section: Personal
        gbc.gridy = row++; form.add(sectionLabel("-- Personal Info --"), gbc);
        gbc.gridy = row++; form.add(lbl("Phone (10 digits) *"), gbc);
        gbc.gridy = row++; txtPhone = fld(); form.add(txtPhone, gbc);
        gbc.gridy = row++; form.add(lbl("Address"), gbc);
        gbc.gridy = row++; txtAddress = fld(); form.add(txtAddress, gbc);
        gbc.gridy = row++; form.add(lbl("Driving License No *"), gbc);
        gbc.gridy = row++; txtLicense = fld(); form.add(txtLicense, gbc);
        gbc.gridy = row++; form.add(lbl("ID Proof Type"), gbc);
        gbc.gridy = row++; cmbIdType = new JComboBox<>(new String[]{"Aadhar","PAN","Passport","Voter ID"});
        cmbIdType.setFont(new Font("Segoe UI", Font.PLAIN, 13)); form.add(cmbIdType, gbc);
        gbc.gridy = row++; form.add(lbl("ID Proof Number"), gbc);
        gbc.gridy = row++; txtIdNo = fld(); form.add(txtIdNo, gbc);

        // Button
        gbc.gridy = row++;
        gbc.insets = new Insets(16, 0, 4, 0);
        JButton btnReg = new JButton("REGISTER NOW");
        btnReg.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btnReg.setBackground(ACCENT); btnReg.setForeground(WHITE);
        btnReg.setFocusPainted(false); btnReg.setBorderPainted(false);
        btnReg.setPreferredSize(new Dimension(0, 42));
        btnReg.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnReg.addActionListener(e -> doRegister());
        form.add(btnReg, gbc);

        main.add(header, BorderLayout.NORTH);
        main.add(new JScrollPane(form), BorderLayout.CENTER);
        setContentPane(main);
    }

    private void doRegister() {
        char[] password = txtPassword.getPassword();
        char[] confirm  = txtConfirmPassword.getPassword();
        try {
            String fullName = txtFullName.getText().trim();
            String username = txtUsername.getText().trim();
            String email    = txtEmail.getText().trim();
            String phone    = txtPhone.getText().trim();
            String address  = txtAddress.getText().trim();
            String license  = txtLicense.getText().trim();
            String idNo     = txtIdNo.getText().trim();

            if (!java.util.Arrays.equals(password, confirm))
                throw new VRMSException("Passwords do not match!");

            User user = new User();
            user.setFullName(fullName);
            user.setUsername(username);
            user.setEmail(email);
            user.setRole("CUSTOMER");

            Customer customer = new Customer();
            customer.setFullName(fullName);
            customer.setEmail(email);
            customer.setPhone(phone);
            customer.setAddress(address);
            customer.setLicenseNo(license);
            customer.setIdProofType((String) cmbIdType.getSelectedItem());
            customer.setIdProofNo(idNo);

            // Validation, duplicate checks, BCrypt hashing and BOTH inserts happen in one DAO transaction.
            userDAO.registerCustomer(user, password, customer);

            JOptionPane.showMessageDialog(this,
                "Registration successful!\n\nYou can now log in as '" + username + "'.",
                "Success", JOptionPane.INFORMATION_MESSAGE);
            dispose();

        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Please check your details", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        } finally {
            PasswordUtil.wipe(password);
            PasswordUtil.wipe(confirm);
        }
    }

    private JLabel sectionLabel(String t) {
        JLabel l = new JLabel(t);
        l.setFont(new Font("Segoe UI", Font.BOLD, 12));
        l.setForeground(new Color(30, 58, 138));
        return l;
    }
    private JLabel lbl(String t) { JLabel l = new JLabel(t); l.setFont(new Font("Segoe UI",Font.BOLD,11)); l.setForeground(new Color(55,65,81)); return l; }
    private JTextField fld() { JTextField f = new JTextField(); styleF(f); return f; }
    private void styleF(JComponent f) { f.setFont(new Font("Segoe UI",Font.PLAIN,13)); f.setPreferredSize(new Dimension(0,34)); f.setBorder(new CompoundBorder(BorderFactory.createLineBorder(new Color(203,213,225)),new EmptyBorder(3,8,3,8))); }
}
