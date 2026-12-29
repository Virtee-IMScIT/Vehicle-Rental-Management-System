package com.vrms.gui;

import com.vrms.dao.*;
import com.vrms.util.SessionManager;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;

public class Dashboard extends JFrame {

    private JPanel statsPanel;

    public Dashboard() {
        setTitle("VRMS — Admin Dashboard");
        setSize(1100, 680);
        setMinimumSize(new Dimension(900, 560));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        buildUI();
    }

    private void buildUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.PAGE_BG);

        // ── TOP BAR ──────────────────────────────────────────
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(Theme.TOPBAR_BG);
        topBar.setPreferredSize(new Dimension(0, 56));
        topBar.setBorder(new CompoundBorder(
            new MatteBorder(0, 0, 1, 0, Theme.BORDER_CLR),
            new EmptyBorder(0, 24, 0, 20)
        ));

        JLabel pageTitle = new JLabel("Dashboard");
        pageTitle.setFont(new Font("Segoe UI", Font.BOLD, 18));
        pageTitle.setForeground(Theme.TEXT_DARK);

        JPanel rightBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        rightBar.setBackground(Theme.TOPBAR_BG);

        JPanel userChip = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        userChip.setBackground(new Color(238, 242, 255));
        userChip.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(new Color(199, 210, 254), 1),
            new EmptyBorder(4, 10, 4, 10)
        ));
        JLabel userIcon = new JLabel("👤 " + SessionManager.getCurrentUser().getFullName());
        userIcon.setFont(Theme.F_BOLD_SM); userIcon.setForeground(Theme.INDIGO);
        JLabel roleTag = new JLabel("ADMIN");
        roleTag.setFont(new Font("Segoe UI", Font.BOLD, 10)); roleTag.setForeground(Theme.INDIGO);
        userChip.add(userIcon); userChip.add(new JLabel("|")); userChip.add(roleTag);

        JButton btnRefresh = Theme.btnOutline("🔄 Refresh", Theme.INDIGO);
        JButton btnLogout  = Theme.btn("Logout", Theme.RED);
        btnRefresh.addActionListener(e -> refreshStats());
        btnLogout.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this,"Logout?","Confirm",JOptionPane.YES_NO_OPTION)==0) {
                SessionManager.logout(); new LoginFrame().setVisible(true); dispose();
            }
        });
        JButton btnPwd = Theme.btn("🔑 Password", Theme.INDIGO);
        btnPwd.addActionListener(e -> ChangePasswordDialog.show(this));
        rightBar.add(userChip); rightBar.add(btnPwd); rightBar.add(btnRefresh); rightBar.add(btnLogout);
        topBar.add(pageTitle, BorderLayout.WEST);
        topBar.add(rightBar, BorderLayout.EAST);

        // ── CONTENT ──────────────────────────────────────────
        JPanel content = new JPanel(new BorderLayout(0, 0));
        content.setBackground(Theme.PAGE_BG);
        content.setBorder(new EmptyBorder(20, 24, 20, 24));

        // Stats
        statsPanel = new JPanel(new GridLayout(1, 5, 14, 0));
        statsPanel.setBackground(Theme.PAGE_BG);
        refreshStats();

        // Section label
        JLabel secLabel = new JLabel("Modules");
        secLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        secLabel.setForeground(Theme.TEXT_MID);
        secLabel.setBorder(new EmptyBorder(18, 0, 10, 0));

        // Module grid
        JPanel grid = new JPanel(new GridLayout(2, 4, 14, 14));
        grid.setBackground(Theme.PAGE_BG);
        grid.add(Theme.moduleCard("🚗","Vehicles","Add, edit & delete fleet",Theme.BLUE,
            e->{ new VehicleFrame().setVisible(true); refreshStats(); }));
        grid.add(Theme.moduleCard("👥","Customers","Manage customer records",Theme.GREEN,
            e->new CustomerFrame().setVisible(true)));
        grid.add(Theme.moduleCard("📋","View Bookings","All bookings & status",Theme.ORANGE,
            e->{ new ViewBookingsFrame().setVisible(true); refreshStats(); }));
        grid.add(Theme.moduleCard("💳","Payments","Record & track payments",Theme.TEAL,
            e->new PaymentFrame().setVisible(true)));
        grid.add(Theme.moduleCard("🔧","Maintenance","Service logs & vehicle status",Theme.RED,
            e->{ new MaintenanceFrame().setVisible(true); refreshStats(); }));
        grid.add(Theme.moduleCard("📊","Reports","Revenue & analytics",Theme.PURPLE,
            e->new ReportsFrame().setVisible(true)));
        grid.add(Theme.moduleCard("⚙️","User Management","Admin/Staff accounts",Theme.INDIGO,
            e->new UserManagementFrame().setVisible(true)));
        grid.add(new JPanel(){{ setBackground(Theme.PAGE_BG); }});

        JPanel topSection = new JPanel(new BorderLayout());
        topSection.setBackground(Theme.PAGE_BG);
        topSection.add(statsPanel, BorderLayout.NORTH);
        topSection.add(secLabel, BorderLayout.CENTER);

        content.add(topSection, BorderLayout.NORTH);
        content.add(grid, BorderLayout.CENTER);

        root.add(topBar, BorderLayout.NORTH);
        root.add(content, BorderLayout.CENTER);
        setContentPane(root);
    }

    private void refreshStats() {
        statsPanel.removeAll();
        try {
            VehicleDAO v = new VehicleDAO(); CustomerDAO c = new CustomerDAO(); BookingDAO b = new BookingDAO();
            int total   = v.getAllVehicles().size();
            int avail   = v.getAvailableVehicles().size();
            int maint   = (int) v.getAllVehicles().stream().filter(x->"Maintenance".equals(x.getAvailability())).count();
            int custs   = c.getAllCustomers().size();
            int books   = b.getTotalBookings();
            double rev  = b.getTotalRevenue();
            statsPanel.add(Theme.statCard("Total Vehicles", String.valueOf(total),   "In fleet",          Theme.BLUE));
            statsPanel.add(Theme.statCard("Available",      String.valueOf(avail),   "Ready to book",     Theme.GREEN));
            statsPanel.add(Theme.statCard("Maintenance",    String.valueOf(maint),   "Under service",     Theme.ORANGE));
            statsPanel.add(Theme.statCard("Bookings",       String.valueOf(books),   "Active + completed",Theme.PURPLE));
            statsPanel.add(Theme.statCard("Revenue",        "₹"+String.format("%,.0f",rev),"Total earned",Theme.TEAL));
        } catch (SQLException ex) { statsPanel.add(new JLabel("Error loading stats")); }
        statsPanel.revalidate(); statsPanel.repaint();
    }
}
