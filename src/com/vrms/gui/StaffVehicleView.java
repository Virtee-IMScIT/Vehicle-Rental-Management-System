package com.vrms.gui;

import com.vrms.dao.VehicleDAO;
import com.vrms.model.Vehicle;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.util.List;

/** Staff can only VIEW vehicles - no add/edit/delete. */
public class StaffVehicleView extends JFrame {

    private JTable table;
    private DefaultTableModel tableModel;
    private VehicleDAO vehicleDAO;
    private JComboBox<String> cmbFilter;

    private static final Color PRIMARY = new Color(16, 185, 129);
    private static final Color WHITE   = Color.WHITE;
    private static final Color BG      = Theme.PAGE_BG;

    public StaffVehicleView() {
        vehicleDAO = new VehicleDAO();
        setTitle("Vehicle Availability - Staff View");
        setSize(1000, 560);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        initUI();
        loadVehicles("All");
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(PRIMARY);
        header.setPreferredSize(new Dimension(0, 55));
        header.setBorder(new EmptyBorder(0, 20, 0, 20));
        JLabel title = new JLabel("🚗  Vehicle Availability (View Only)");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16)); title.setForeground(WHITE);
        header.add(title, BorderLayout.WEST);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        toolbar.setBackground(WHITE);
        toolbar.setBorder(new MatteBorder(0, 0, 1, 0, Theme.BORDER_CLR));

        cmbFilter = new JComboBox<>(new String[]{"All", "Available", "Rented", "Maintenance"});
        cmbFilter.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        JButton btnFilter  = btn("🔍 Filter", PRIMARY);
        JButton btnRefresh = btn("🔄 Refresh", new Color(37, 99, 235));
        JButton btnDetails = btn("👁 View Details", new Color(124, 58, 237));

        toolbar.add(new JLabel("Status: ")); toolbar.add(cmbFilter);
        toolbar.add(btnFilter); toolbar.add(btnRefresh); toolbar.add(btnDetails);

        String[] cols = {"Vehicle ID","Name","Type","Brand","Model","Year","Fuel","Seats","Rent/Day (₹)","Status"};
        tableModel = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        table = new JTable(tableModel);
        styleTable(table);

        btnFilter.addActionListener(e -> loadVehicles((String) cmbFilter.getSelectedItem()));
        btnRefresh.addActionListener(e -> loadVehicles((String) cmbFilter.getSelectedItem()));
        btnDetails.addActionListener(e -> viewDetails());

        JPanel center = new JPanel(new BorderLayout());
        center.add(toolbar, BorderLayout.NORTH);
        center.add(new JScrollPane(table), BorderLayout.CENTER);

        JLabel info = new JLabel("  ℹ Staff can view vehicle details only. Contact Admin to add/edit vehicles.");
        info.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        info.setForeground(Theme.TEXT_LIGHT);
        info.setBorder(new EmptyBorder(5, 10, 5, 10));
        info.setBackground(new Color(240, 253, 244)); info.setOpaque(true);

        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(info, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void loadVehicles(String filter) {
        try {
            tableModel.setRowCount(0);
            List<Vehicle> list;
            if ("Available".equals(filter)) list = vehicleDAO.getAvailableVehicles();
            else list = vehicleDAO.getAllVehicles();
            for (Vehicle v : list) {
                if (!"All".equals(filter) && !"Available".equals(filter) && !filter.equals(v.getAvailability())) continue;
                tableModel.addRow(new Object[]{
                    v.getVehicleId(), v.getVehicleName(), v.getVehicleType(),
                    v.getBrand(), v.getModel(), v.getYear(), v.getFuelType(),
                    v.getSeats(), "₹" + v.getRentPerDay(), v.getAvailability()
                });
            }
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage()); }
    }

    private void viewDetails() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, "Select a vehicle."); return; }
        String id = (String) tableModel.getValueAt(row, 0);
        try {
            Vehicle v = vehicleDAO.getVehicleById(id);
            if (v == null) return;
            String info = String.format(
                "═══════════════════════════════\n  VEHICLE DETAILS\n═══════════════════════════════\n" +
                "  ID       : %s\n  Name     : %s\n  Type     : %s\n  Brand    : %s\n" +
                "  Model    : %s\n  Year     : %d\n  Color    : %s\n  Fuel     : %s\n" +
                "  Seats    : %d\n  Rent/Day : ₹%.2f\n  Status   : %s\n═══════════════════════════════",
                v.getVehicleId(), v.getVehicleName(), v.getVehicleType(), v.getBrand(),
                v.getModel(), v.getYear(), v.getColor(), v.getFuelType(),
                v.getSeats(), v.getRentPerDay(), v.getAvailability()
            );
            JTextArea area = new JTextArea(info);
            area.setFont(new Font("Courier New", Font.PLAIN, 12)); area.setEditable(false);
            JOptionPane.showMessageDialog(this, area, "Vehicle Details", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage()); }
    }

    private JButton btn(String t, Color bg) {
        JButton b = new JButton(t); b.setFont(new Font("Segoe UI", Font.BOLD, 12));
        b.setBackground(bg); b.setForeground(WHITE); b.setFocusPainted(false); b.setBorderPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setBorder(new EmptyBorder(6, 12, 6, 12));
        return b;
    }

    private void styleTable(JTable t) {
        t.setRowHeight(28); t.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        t.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        t.getTableHeader().setBackground(PRIMARY); t.getTableHeader().setForeground(WHITE);
        t.setSelectionBackground(new Color(209, 250, 229)); t.setGridColor(Theme.BORDER_CLR);
        t.getColumnModel().getColumn(9).setCellRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable tbl, Object val, boolean sel, boolean foc, int r, int c) {
                Component comp = super.getTableCellRendererComponent(tbl, val, sel, foc, r, c);
                String v = val != null ? val.toString() : "";
                if ("Available".equals(v)) comp.setForeground(new Color(5, 150, 105));
                else if ("Rented".equals(v)) comp.setForeground(new Color(220, 38, 38));
                else comp.setForeground(new Color(245, 158, 11));
                ((JLabel) comp).setHorizontalAlignment(SwingConstants.CENTER);
                return comp;
            }
        });
    }
}
