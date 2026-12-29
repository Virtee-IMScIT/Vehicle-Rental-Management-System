package com.vrms.gui;

import com.vrms.dao.VehicleDAO;
import com.vrms.model.Vehicle;
import com.vrms.util.SessionManager;

import com.vrms.util.VRMSException;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.util.List;

public class VehicleFrame extends JFrame {

    private JTable table;
    private DefaultTableModel model;
    private VehicleDAO vehicleDAO;
    private JTextField txtSearch;
    private JComboBox<String> cmbType;
    private List<Vehicle> vehicles;

    public VehicleFrame() {
        vehicleDAO = new VehicleDAO();
        setTitle("Vehicle Management");
        setSize(1100, 640);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        buildUI();
        load();
    }

    private void buildUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.PAGE_BG);

        root.add(Theme.pageHeader("🚗", "Vehicle Management", "Add, edit, delete and manage your fleet", Theme.BLUE), BorderLayout.NORTH);

        // Summary cards
        JPanel summary = new JPanel(new GridLayout(1, 3, 12, 0));
        summary.setBackground(Theme.PAGE_BG);
        summary.setBorder(new EmptyBorder(14, 16, 0, 16));
        try {
            int total = vehicleDAO.getAllVehicles().size();
            int avail = vehicleDAO.getAvailableVehicles().size();
            summary.add(Theme.statCard("Total Vehicles", String.valueOf(total), "In fleet", Theme.BLUE));
            summary.add(Theme.statCard("Available",      String.valueOf(avail), "Ready", Theme.GREEN));
            summary.add(Theme.statCard("Unavailable",    String.valueOf(total-avail), "Rented/Maintenance", Theme.ORANGE));
        } catch (Exception e) {}

        // Toolbar
        JPanel toolbar = Theme.toolbar();
        txtSearch = Theme.field(""); txtSearch.setPreferredSize(new Dimension(180, 34));
        cmbType   = Theme.combo(new String[]{"All Types","Car","Bike","SUV","Van","Truck"});
        cmbType.setPreferredSize(new Dimension(130, 34));

        JButton btnSearch  = Theme.btn("🔍 Search", Theme.BLUE);
        JButton btnAdd     = Theme.btn("➕ Add Vehicle", Theme.GREEN);
        JButton btnEdit    = Theme.btn("✏ Edit", Theme.ORANGE);
        JButton btnDelete  = Theme.btn("🗑 Delete", Theme.RED);
        JButton btnRefresh = Theme.btnOutline("🔄 Refresh", Theme.TEXT_MID);

        toolbar.add(new JLabel("Search: ")); toolbar.add(txtSearch);
        toolbar.add(new JLabel("Type: ")); toolbar.add(cmbType);
        toolbar.add(btnSearch); toolbar.add(btnAdd); toolbar.add(btnEdit);
        toolbar.add(btnDelete); toolbar.add(btnRefresh);

        // Table
        String[] cols = {"Vehicle ID","Name","Type","Brand","Model","Year","Fuel","Seats","₹/Day","Status"};
        model = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        table = new JTable(model);
        Theme.styleTable(table, Theme.BLUE);
        // Status column renderer
        table.getColumnModel().getColumn(9).setCellRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t,Object val,boolean sel,boolean foc,int r,int c){
                JLabel l=(JLabel)super.getTableCellRendererComponent(t,val,sel,foc,r,c);
                String v=val!=null?val.toString():"";
                if("Available".equals(v)){l.setForeground(Theme.GREEN);l.setBackground(sel?t.getSelectionBackground():new Color(240,253,244));}
                else if("Rented".equals(v)){l.setForeground(Theme.BLUE);l.setBackground(sel?t.getSelectionBackground():new Color(239,246,255));}
                else{l.setForeground(Theme.ORANGE);l.setBackground(sel?t.getSelectionBackground():new Color(255,251,235));}
                l.setFont(l.getFont().deriveFont(Font.BOLD)); l.setHorizontalAlignment(SwingConstants.CENTER);
                l.setBorder(new EmptyBorder(0,8,0,8)); return l;
            }
        });

        btnSearch.addActionListener(e -> search());
        btnRefresh.addActionListener(e -> { txtSearch.setText(""); cmbType.setSelectedIndex(0); load(); });
        btnAdd.addActionListener(e -> { new VehicleDialog(this, null, vehicleDAO).setVisible(true); load(); });
        btnEdit.addActionListener(e -> editVehicle());
        btnDelete.addActionListener(e -> deleteVehicle());
        cmbType.addActionListener(e -> load());
        txtSearch.addKeyListener(new KeyAdapter(){ public void keyPressed(KeyEvent e){ if(e.getKeyCode()==KeyEvent.VK_ENTER) search(); }});

        JPanel center = new JPanel(new BorderLayout());
        center.setBackground(Theme.PAGE_BG);
        center.setBorder(new EmptyBorder(12, 16, 16, 16));
        center.add(toolbar, BorderLayout.NORTH);
        center.add(Theme.scroll(table), BorderLayout.CENTER);
        center.add(Theme.infoBar("Double-click a row to view details", Theme.PAGE_BG), BorderLayout.SOUTH);

        root.add(summary, BorderLayout.NORTH);
        JPanel mainContent = new JPanel(new BorderLayout());
        mainContent.setBackground(Theme.PAGE_BG);
        mainContent.add(summary, BorderLayout.NORTH);
        mainContent.add(center, BorderLayout.CENTER);

        root.add(Theme.pageHeader("🚗","Vehicle Management","Add, edit, delete and manage your fleet",Theme.BLUE), BorderLayout.NORTH);
        root.add(mainContent, BorderLayout.CENTER);
        setContentPane(root);
    }

    private void load() {
        try {
            model.setRowCount(0);
            String type = (String) cmbType.getSelectedItem();
            vehicles = "All Types".equals(type) ? vehicleDAO.getAllVehicles() : vehicleDAO.getAllVehiclesByType(type);
            for (Vehicle v : vehicles)
                model.addRow(new Object[]{v.getVehicleId(),v.getVehicleName(),v.getVehicleType(),
                    v.getBrand(),v.getModel(),v.getYear(),v.getFuelType(),v.getSeats(),"₹"+v.getRentPerDay(),v.getAvailability()});
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, ex.getMessage()); }
    }

    private void search() {
        try {
            String kw = txtSearch.getText().trim();
            model.setRowCount(0);
            vehicles = vehicleDAO.getAllVehicles();
            for (Vehicle v : vehicles) {
                if (kw.isEmpty() || v.getVehicleName().toLowerCase().contains(kw.toLowerCase())
                        || v.getVehicleType().toLowerCase().contains(kw.toLowerCase())
                        || v.getBrand().toLowerCase().contains(kw.toLowerCase())) {
                    model.addRow(new Object[]{v.getVehicleId(),v.getVehicleName(),v.getVehicleType(),
                        v.getBrand(),v.getModel(),v.getYear(),v.getFuelType(),v.getSeats(),"₹"+v.getRentPerDay(),v.getAvailability()});
                }
            }
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, ex.getMessage()); }
    }

    private void editVehicle() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this,"Select a vehicle."); return; }
        try {
            Vehicle v = vehicleDAO.getVehicleById((String) model.getValueAt(row, 0));
            new VehicleDialog(this, v, vehicleDAO).setVisible(true); load();
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, ex.getMessage()); }
    }

    private void deleteVehicle() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this,"Select a vehicle."); return; }
        String id = (String) model.getValueAt(row, 0);
        String name = (String) model.getValueAt(row, 1);
        if (JOptionPane.showConfirmDialog(this,"Delete vehicle '"+name+"'?\nThis cannot be undone.","Confirm Delete",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)==0) {
            try { vehicleDAO.deleteVehicle(id); load(); JOptionPane.showMessageDialog(this,"✅ Vehicle deleted."); }
            catch (VRMSException ex) { JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot delete", JOptionPane.WARNING_MESSAGE); }
            catch (SQLException ex) { JOptionPane.showMessageDialog(this,"Database error:\n"+ex.getMessage(),"Error",JOptionPane.ERROR_MESSAGE); }
        }
    }
}
