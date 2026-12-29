package com.vrms.gui;

import com.vrms.dao.UserDAO;
import com.vrms.model.User;
import com.vrms.util.*;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;

public class LoginFrame extends JFrame {

    private JTextField     txtUsername;
    private JPasswordField txtPassword;
    private JTextField     txtCaptcha;
    private JLabel         lblCaptcha;
    private String         currentCaptcha;
    private UserDAO        userDAO;

    public LoginFrame() {
        userDAO = new UserDAO();
        setTitle("VRMS — Vehicle Rental Management");
        setSize(900, 580);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setMinimumSize(new Dimension(820, 540));
        setResizable(true);
        buildUI();
        refreshCaptcha();
    }

    private void buildUI() {
        JPanel root = new JPanel(new BorderLayout());

        // ── LEFT PANEL (branding) ─────────────────────────────
        JPanel left = new JPanel() {
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                // Gradient background
                GradientPaint gp = new GradientPaint(0, 0, new Color(15,23,42), 0, getHeight(), new Color(30,41,100));
                g2.setPaint(gp); g2.fillRect(0, 0, getWidth(), getHeight());
                // Decorative circles
                g2.setColor(new Color(99, 102, 241, 30));
                g2.fillOval(-60, -60, 280, 280);
                g2.fillOval(getWidth()-120, getHeight()-120, 240, 240);
                g2.setColor(new Color(99, 102, 241, 15));
                g2.fillOval(30, getHeight()-180, 200, 200);
            }
        };
        left.setPreferredSize(new Dimension(340, 0));
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setBorder(new EmptyBorder(60, 40, 40, 40));

        JLabel carIcon = new JLabel("🚗");
        carIcon.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 56));
        carIcon.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel brand = new JLabel("VRMS");
        brand.setFont(new Font("Segoe UI", Font.BOLD, 38));
        brand.setForeground(Color.WHITE);
        brand.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel tagline = new JLabel("<html><center>Vehicle Rental<br>Management System</center></html>");
        tagline.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        tagline.setForeground(new Color(148, 163, 184));
        tagline.setHorizontalAlignment(SwingConstants.CENTER);
        tagline.setAlignmentX(Component.CENTER_ALIGNMENT);

        // Divider
        JSeparator sep = new JSeparator();
        sep.setForeground(new Color(255,255,255,40));
        sep.setMaximumSize(new Dimension(200, 1));

        // Role badges
        JPanel badges = new JPanel(new GridLayout(3, 1, 0, 8));
        badges.setOpaque(false);
        badges.add(roleBadge("🔑  Admin", "Full system control", new Color(239, 68, 68)));
        badges.add(roleBadge("🛠  Staff", "Day-to-day operations", new Color(245, 158, 11)));
        badges.add(roleBadge("👤  Customer", "Book & manage rentals", new Color(16, 185, 129)));

        left.add(carIcon);
        left.add(Box.createVerticalStrut(12));
        left.add(brand);
        left.add(Box.createVerticalStrut(6));
        left.add(tagline);
        left.add(Box.createVerticalStrut(30));
        left.add(sep);
        left.add(Box.createVerticalStrut(24));
        left.add(badges);
        left.add(Box.createVerticalGlue());

        JLabel version = new JLabel("v3.0  •  All rights reserved");
        version.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        version.setForeground(new Color(100, 116, 139));
        version.setAlignmentX(Component.CENTER_ALIGNMENT);
        left.add(version);

        // ── RIGHT PANEL (login form) ──────────────────────────
        JPanel right = new JPanel(new GridBagLayout());
        right.setBackground(new Color(248, 250, 252));

        JPanel card = new JPanel();
        card.setBackground(Color.WHITE);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
            new EmptyBorder(36, 36, 36, 36)
        ));

        JLabel loginTitle = new JLabel("Welcome back");
        loginTitle.setFont(new Font("Segoe UI", Font.BOLD, 22));
        loginTitle.setForeground(new Color(15, 23, 42));
        loginTitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel loginSub = new JLabel("Sign in to your account");
        loginSub.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        loginSub.setForeground(new Color(100, 116, 139));
        loginSub.setAlignmentX(Component.LEFT_ALIGNMENT);

        txtUsername = Theme.field(""); txtUsername.setAlignmentX(Component.LEFT_ALIGNMENT);
        txtPassword = Theme.passField(); txtPassword.setAlignmentX(Component.LEFT_ALIGNMENT);
        txtCaptcha  = Theme.field(""); txtCaptcha.setAlignmentX(Component.LEFT_ALIGNMENT);

        // Captcha row
        JPanel captchaRow = new JPanel(new BorderLayout(8, 0));
        captchaRow.setBackground(Color.WHITE);
        captchaRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblCaptcha = new JLabel();
        lblCaptcha.setFont(new Font("Courier New", Font.BOLD, 22));
        lblCaptcha.setForeground(new Color(99, 102, 241));
        lblCaptcha.setOpaque(true);
        lblCaptcha.setBackground(new Color(238, 242, 255));
        lblCaptcha.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(new Color(199, 210, 254), 2),
            new EmptyBorder(6, 16, 6, 16)
        ));
        lblCaptcha.setHorizontalAlignment(SwingConstants.CENTER);
        JButton btnRefresh = Theme.btnOutline("↻ New", new Color(99, 102, 241));
        btnRefresh.addActionListener(e -> { refreshCaptcha(); txtCaptcha.setText(""); });
        captchaRow.add(lblCaptcha, BorderLayout.CENTER);
        captchaRow.add(btnRefresh, BorderLayout.EAST);

        JButton btnLogin = Theme.btn("  Sign In  →", new Color(99, 102, 241));
        btnLogin.setFont(new Font("Segoe UI", Font.BOLD, 14));
        btnLogin.setPreferredSize(new Dimension(Integer.MAX_VALUE, 44));
        btnLogin.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        btnLogin.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnLogin.addActionListener(e -> doLogin());

        JButton btnRegister = Theme.btnOutline("New customer? Register here", new Color(16, 185, 129));
        btnRegister.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        btnRegister.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnRegister.addActionListener(e -> new RegisterFrame().setVisible(true));

        card.add(loginTitle); card.add(Box.createVerticalStrut(4));
        card.add(loginSub);  card.add(Box.createVerticalStrut(24));
        card.add(formRow("Username", txtUsername));    card.add(Box.createVerticalStrut(14));
        card.add(formRow("Password", txtPassword));    card.add(Box.createVerticalStrut(14));
        card.add(Theme.label("Security Captcha"));     card.add(Box.createVerticalStrut(6));
        card.add(captchaRow);                          card.add(Box.createVerticalStrut(8));
        card.add(formRow("Enter code above", txtCaptcha)); card.add(Box.createVerticalStrut(22));
        card.add(btnLogin); card.add(Box.createVerticalStrut(10));
        card.add(btnRegister);

        txtPassword.addKeyListener(new KeyAdapter() { public void keyPressed(KeyEvent e) { if (e.getKeyCode()==KeyEvent.VK_ENTER) doLogin(); } });
        txtCaptcha.addKeyListener(new KeyAdapter()  { public void keyPressed(KeyEvent e) { if (e.getKeyCode()==KeyEvent.VK_ENTER) doLogin(); } });

        right.add(card, new GridBagConstraints());

        root.add(left, BorderLayout.WEST);
        root.add(right, BorderLayout.CENTER);
        setContentPane(root);
    }

    private JPanel formRow(String labelText, JComponent field) {
        JPanel p = new JPanel(); p.setBackground(Color.WHITE);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel lbl = Theme.label(labelText); lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(lbl); p.add(Box.createVerticalStrut(5)); p.add(field);
        return p;
    }

    private JPanel roleBadge(String role, String desc, Color color) {
        JPanel p = new JPanel(new BorderLayout(10, 0));
        p.setOpaque(false);
        p.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(new Color(255,255,255,20), 1),
            new EmptyBorder(8, 12, 8, 12)
        ));
        JLabel roleL = new JLabel(role); roleL.setFont(new Font("Segoe UI", Font.BOLD, 12)); roleL.setForeground(color);
        JLabel descL = new JLabel(desc); descL.setFont(new Font("Segoe UI", Font.PLAIN, 11)); descL.setForeground(new Color(148,163,184));
        p.add(roleL, BorderLayout.WEST); p.add(descL, BorderLayout.EAST);
        return p;
    }

    private void doLogin() {
        String username = txtUsername.getText().trim();
        char[] password = txtPassword.getPassword();          // NOT trimmed: spaces may be part of a password
        String captcha  = txtCaptcha.getText().trim().toUpperCase();
        try {
            if (username.isEmpty() || password.length == 0) { showErr("Please enter username and password."); return; }
            if (!captcha.equals(currentCaptcha)) { showErr("Invalid captcha!"); refreshCaptcha(); txtCaptcha.setText(""); return; }
            User user = userDAO.login(username, password);
            if (user != null) {
                SessionManager.login(user);
                if ("CUSTOMER".equals(user.getRole())) new CustomerDashboard().setVisible(true);
                else if ("STAFF".equals(user.getRole())) new StaffDashboard().setVisible(true);
                else new Dashboard().setVisible(true);
                dispose();
            } else { showErr("Invalid username or password."); refreshCaptcha(); txtCaptcha.setText(""); }
        } catch (AccessDeniedException ex) {
            showErr(ex.getMessage()); refreshCaptcha(); txtCaptcha.setText("");
        } catch (SQLException ex) {
            showErr("Database error:\n" + ex.getMessage());
        } finally {
            PasswordUtil.wipe(password);
            txtPassword.setText("");
        }
    }

    private void refreshCaptcha() { currentCaptcha = SessionManager.generateCaptcha(); lblCaptcha.setText(currentCaptcha); }
    private void showErr(String msg) { JOptionPane.showMessageDialog(this, msg, "Error", JOptionPane.ERROR_MESSAGE); }
}
