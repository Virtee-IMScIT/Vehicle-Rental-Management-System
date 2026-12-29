package com.vrms.gui;
// Uses Theme design system

import com.vrms.dao.BookingDAO;
import com.vrms.dao.CustomerDAO;
import com.vrms.dao.VehicleDAO;
import com.vrms.util.SessionManager;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;

/**
 * Staff Dashboard - Day-to-day operations only.
 * Staff CANNOT: Edit/Update/Delete/Create vehicles, customers, users, bookings, payments, reports.
 * Staff CAN: Check vehicle availability, assist customers, manage vehicle pickup/return,
 *            update booking status (active/completed), and full CRUD on Maintenance.
 */
public class StaffDashboard extends JFrame {

    private static final Color PRIMARY   = new Color(30, 58, 138);
    private static final Color STAFF_CLR = new Color(15, 118, 110);
    private static final Color WHITE     = Color.WHITE;
    private static final Color BG        = new Color(248, 250, 252);

    public StaffDashboard() {
        setTitle("VRMS - Staff Portal");
        setSize(900, 620);
        setMinimumSize(new Dimension(780, 520));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        initUI();
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        // Top bar
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(STAFF_CLR);
        topBar.setPreferredSize(new Dimension(0, 55));
        topBar.setBorder(new EmptyBorder(0, 20, 0, 20));

        JLabel appTitle = new JLabel("🛠  Vehicle Rental - Staff Portal");
        appTitle.setFont(Theme.F_TITLE);
        appTitle.setForeground(WHITE);

        JPanel rightPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 12));
        rightPanel.setBackground(STAFF_CLR);

        String userInfo = "👤 " + SessionManager.getCurrentUser().getFullName() + "  |  STAFF";
        JLabel lblUser = new JLabel(userInfo);
        lblUser.setFont(Theme.F_BODY);
        lblUser.setForeground(new Color(200, 230, 225));

        JButton btnLogout = new JButton("Logout");
        btnLogout.setFont(Theme.F_BTN);
        btnLogout.setBackground(new Color(234, 88, 12));
        btnLogout.setForeground(WHITE);
        btnLogout.setBorderPainted(false);
        btnLogout.setFocusPainted(false);
        btnLogout.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnLogout.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(this, "Logout?", "Confirm", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                SessionManager.logout();
                new LoginFrame().setVisible(true);
                dispose();
            }
        });

        rightPanel.add(lblUser);
        JButton btnPwd = new JButton("🔑 Password");
        btnPwd.setFont(Theme.F_BTN); btnPwd.setBackground(Theme.INDIGO); btnPwd.setForeground(WHITE);
        btnPwd.setBorderPainted(false); btnPwd.setFocusPainted(false);
        btnPwd.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnPwd.addActionListener(e -> ChangePasswordDialog.show(this));
        rightPanel.add(btnPwd);
        rightPanel.add(btnLogout);
        topBar.add(appTitle, BorderLayout.WEST);
        topBar.add(rightPanel, BorderLayout.EAST);

        // Stats Panel
        JPanel statsPanel = new JPanel(new GridLayout(1, 3, 15, 0));
        statsPanel.setBackground(BG);
        statsPanel.setBorder(new EmptyBorder(20, 25, 10, 25));

        try {
            VehicleDAO vDao = new VehicleDAO();
            BookingDAO bDao = new BookingDAO();
            CustomerDAO cDao = new CustomerDAO();
            int avail = vDao.getAvailableVehicles().size();
            int totalV = vDao.getAllVehicles().size();
            int totalB = bDao.getTotalBookings();
            statsPanel.add(statCard("Available Vehicles", avail + " / " + totalV, new Color(16, 185, 129)));
            statsPanel.add(statCard("📋 Total Bookings", String.valueOf(totalB), new Color(59, 130, 246)));
            statsPanel.add(statCard("👥 Customers", String.valueOf(cDao.getAllCustomers().size()), new Color(139, 92, 246)));
        } catch (SQLException ex) {
            statsPanel.add(new JLabel("Stats unavailable"));
        }

        // Grid of allowed module cards
        JPanel grid = new JPanel(new GridLayout(3, 3, 18, 18));
        grid.setBackground(BG);
        grid.setBorder(new EmptyBorder(10, 25, 25, 25));

        grid.add(moduleCard("🚗 Vehicle Availability", "Check & view available vehicles", new Color(16, 185, 129),
                e -> new StaffVehicleView().setVisible(true)));
        grid.add(moduleCard("👥 Customer Details", "View & verify customer information", new Color(124, 58, 237),
                e -> new StaffCustomerView().setVisible(true)));
        grid.add(moduleCard("🆕 Create Booking", "Assist customer with new booking — advance payment required", new Color(37, 99, 235),
                e -> new BookingFrame().setVisible(true)));
        grid.add(moduleCard("📋 Bookings Management", "Assist customers, manage pickup/return & update status", new Color(217, 119, 6),
                e -> new StaffBookingView().setVisible(true)));
        grid.add(moduleCard("🔧 Maintenance", "Full CRUD — Log & manage vehicle maintenance", new Color(234, 88, 12),
                e -> new MaintenanceFrame().setVisible(true)));
        grid.add(moduleCard("📊 View Reports", "View revenue & booking reports", new Color(220, 38, 38),
                e -> new ReportsFrame().setVisible(true)));
        grid.add(moduleCard("💳 Payment Records", "View payment history", new Color(5, 150, 105),
                e -> new StaffPaymentView().setVisible(true)));

        JPanel centerAndGrid = new JPanel(new BorderLayout());
        centerAndGrid.setBackground(BG);
        centerAndGrid.add(statsPanel, BorderLayout.NORTH);
        centerAndGrid.add(grid, BorderLayout.CENTER);

        root.add(topBar, BorderLayout.NORTH);
        root.add(centerAndGrid, BorderLayout.CENTER);
        setContentPane(root);
    }

    private JPanel statCard(String label, String value, Color color) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(WHITE);
        card.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
            new EmptyBorder(15, 18, 15, 18)
        ));
        JPanel accent = new JPanel(); accent.setBackground(color); accent.setPreferredSize(new Dimension(0, 4));
        JLabel valLabel = new JLabel(value);
        valLabel.setFont(new Font("Segoe UI", Font.BOLD, 22)); valLabel.setForeground(color);
        JLabel nameLabel = new JLabel(label);
        nameLabel.setFont(Theme.F_BODY); nameLabel.setForeground(new Color(107, 114, 128));
        card.add(accent, BorderLayout.NORTH);
        card.add(valLabel, BorderLayout.CENTER);
        card.add(nameLabel, BorderLayout.SOUTH);
        return card;
    }

    private JPanel moduleCard(String title, String desc, Color color, ActionListener action) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(WHITE);
        card.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
            new EmptyBorder(20, 20, 20, 20)
        ));
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        JPanel bar = new JPanel(); bar.setBackground(color); bar.setPreferredSize(new Dimension(0, 5));
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(Theme.F_HEADING); titleLabel.setForeground(color);
        JLabel descLabel = new JLabel("<html><div style='width:150px'>" + desc + "</div></html>");
        descLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11)); descLabel.setForeground(new Color(107, 114, 128));
        JButton btn = new JButton("Open →");
        btn.setFont(new Font("Segoe UI", Font.BOLD, 11)); btn.setBackground(color); btn.setForeground(WHITE);
        btn.setFocusPainted(false); btn.setBorderPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.addActionListener(action);
        JPanel content = new JPanel(); content.setBackground(WHITE);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.add(titleLabel); content.add(Box.createVerticalStrut(8));
        content.add(descLabel); content.add(Box.createVerticalStrut(12)); content.add(btn);
        card.add(bar, BorderLayout.NORTH); card.add(content, BorderLayout.CENTER);
        card.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { card.setBackground(new Color(245,250,255)); content.setBackground(new Color(245,250,255)); }
            public void mouseExited(MouseEvent e)  { card.setBackground(WHITE); content.setBackground(WHITE); }
        });
        return card;
    }
}
