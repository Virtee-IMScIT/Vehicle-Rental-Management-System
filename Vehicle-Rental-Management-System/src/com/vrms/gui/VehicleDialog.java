package com.vrms.gui;

import com.vrms.dao.VehicleDAO;
import com.vrms.model.Vehicle;
import com.vrms.util.SessionManager;
import com.vrms.util.VRMSException;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.sql.SQLException;

public class VehicleDialog extends JDialog {

    private JTextField txtId, txtName, txtBrand, txtModel, txtYear, txtColor, txtRent, txtSeats;
    private JComboBox<String> cmbType, cmbFuel, cmbStatus;
    private JTextArea txtDesc;
    private VehicleDAO vehicleDAO;
    private Vehicle existing;
    private boolean isEdit;

    private static final Color PRIMARY = new Color(37, 99, 235);
    private static final Color WHITE   = Color.WHITE;

    public VehicleDialog(Frame parent, Vehicle vehicle, VehicleDAO dao) {
        super(parent, vehicle == null ? "Add New Vehicle" : "Edit Vehicle", true);
        this.vehicleDAO = dao;
        this.existing = vehicle;
        this.isEdit = vehicle != null;
        setSize(520, 600);
        setLocationRelativeTo(parent);
        setResizable(false);
        initUI();
        if (isEdit) populateFields();
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());

        // Header
        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 20, 14));
        header.setBackground(PRIMARY);
        JLabel title = new JLabel(isEdit ? "✏️  Edit Vehicle Details" : "➕  Add New Vehicle");
        title.setFont(new Font("Segoe UI", Font.BOLD, 15));
        title.setForeground(WHITE);
        header.add(title);

        // Form
        JPanel form = new JPanel(new GridLayout(0, 2, 10, 8));
        form.setBackground(WHITE);
        form.setBorder(new EmptyBorder(18, 24, 18, 24));

        form.add(label("Vehicle ID *")); txtId = field(); if(isEdit) txtId.setEditable(false); form.add(txtId);
        form.add(label("Vehicle Name *")); txtName = field(); form.add(txtName);
        form.add(label("Type *")); cmbType = new JComboBox<>(new String[]{"Car","Bike","SUV","Van","Truck"}); style(cmbType); form.add(cmbType);
        form.add(label("Brand *")); txtBrand = field(); form.add(txtBrand);
        form.add(label("Model *")); txtModel = field(); form.add(txtModel);
        form.add(label("Year *")); txtYear = field(); form.add(txtYear);
        form.add(label("Color")); txtColor = field(); form.add(txtColor);
        form.add(label("Rent Per Day (₹) *")); txtRent = field(); form.add(txtRent);
        form.add(label("Fuel Type")); cmbFuel = new JComboBox<>(new String[]{"Petrol","Diesel","Electric","CNG"}); style(cmbFuel); form.add(cmbFuel);
        form.add(label("Seats")); txtSeats = field(); txtSeats.setText("5"); form.add(txtSeats);
        form.add(label("Availability")); cmbStatus = new JComboBox<>(new String[]{"Available","Rented","Maintenance"}); style(cmbStatus); form.add(cmbStatus);
        form.add(label("Description")); txtDesc = new JTextArea(3, 15); txtDesc.setFont(new Font("Segoe UI",Font.PLAIN,12)); form.add(new JScrollPane(txtDesc));

        // Buttons
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 10));
        btnPanel.setBackground(new Color(248, 250, 252));
        btnPanel.setBorder(new MatteBorder(1,0,0,0, new Color(226,232,240)));
        JButton btnSave   = btn("💾 Save", new Color(5,150,105));
        JButton btnCancel = btn("Cancel", new Color(107,114,128));
        btnSave.addActionListener(e -> save());
        btnCancel.addActionListener(e -> dispose());
        btnPanel.add(btnCancel);
        btnPanel.add(btnSave);

        root.add(header, BorderLayout.NORTH);
        root.add(form, BorderLayout.CENTER);
        root.add(btnPanel, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void populateFields() {
        txtId.setText(existing.getVehicleId());
        txtName.setText(existing.getVehicleName());
        cmbType.setSelectedItem(existing.getVehicleType());
        txtBrand.setText(existing.getBrand());
        txtModel.setText(existing.getModel());
        txtYear.setText(String.valueOf(existing.getYear()));
        txtColor.setText(existing.getColor());
        txtRent.setText(String.valueOf(existing.getRentPerDay()));
        cmbFuel.setSelectedItem(existing.getFuelType());
        txtSeats.setText(String.valueOf(existing.getSeats()));
        cmbStatus.setSelectedItem(existing.getAvailability());
        txtDesc.setText(existing.getDescription());
    }

    private void save() {
        try {
            String id      = txtId.getText().trim();
            String name    = txtName.getText().trim();
            String brand   = txtBrand.getText().trim();
            String model   = txtModel.getText().trim();
            String yearStr = txtYear.getText().trim();
            String rentStr = txtRent.getText().trim();
            String seats   = txtSeats.getText().trim();

            SessionManager.validateNotEmpty(id,    "Vehicle ID");
            SessionManager.validateNotEmpty(name,  "Vehicle Name");
            SessionManager.validateNotEmpty(brand, "Brand");
            SessionManager.validateNotEmpty(model, "Model");
            SessionManager.validateNotEmpty(yearStr,"Year");
            SessionManager.validateNotEmpty(rentStr,"Rent Per Day");

            int year; double rent; int numSeats;
            try { year = Integer.parseInt(yearStr); } catch(NumberFormatException e){ throw new VRMSException("Year must be a valid number."); }
            try { rent = Double.parseDouble(rentStr); } catch(NumberFormatException e){ throw new VRMSException("Rent must be a valid number."); }
            try { numSeats = Integer.parseInt(seats); } catch(NumberFormatException e){ numSeats = 5; }

            SessionManager.validateRentPerDay(rent);
            if (year < 1990 || year > 2030) throw new VRMSException("Year must be between 1990 and 2030.");

            Vehicle v = new Vehicle();
            v.setVehicleId(id);
            v.setVehicleName(name);
            v.setVehicleType((String) cmbType.getSelectedItem());
            v.setBrand(brand);
            v.setModel(model);
            v.setYear(year);
            v.setColor(txtColor.getText().trim());
            v.setRentPerDay(rent);
            v.setFuelType((String) cmbFuel.getSelectedItem());
            v.setSeats(numSeats);
            v.setAvailability((String) cmbStatus.getSelectedItem());
            v.setDescription(txtDesc.getText().trim());

            boolean success;
            if (isEdit) {
                success = vehicleDAO.updateVehicle(v);
            } else {
                if (vehicleDAO.vehicleIdExists(id)) throw new VRMSException("Vehicle ID '" + id + "' already exists!");
                success = vehicleDAO.addVehicle(v);
            }

            if (success) {
                JOptionPane.showMessageDialog(this, "Vehicle " + (isEdit ? "updated" : "added") + " successfully!");
                dispose();
            }
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validation Error", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JLabel label(String t) { JLabel l = new JLabel(t); l.setFont(new Font("Segoe UI",Font.BOLD,12)); return l; }
    private JTextField field() { JTextField f = new JTextField(); f.setFont(new Font("Segoe UI",Font.PLAIN,13)); f.setBorder(new CompoundBorder(BorderFactory.createLineBorder(new Color(203,213,225)), new EmptyBorder(4,8,4,8))); return f; }
    private void style(JComboBox<?> c) { c.setFont(new Font("Segoe UI",Font.PLAIN,13)); }
    private JButton btn(String t, Color bg) { JButton b = new JButton(t); b.setFont(new Font("Segoe UI",Font.BOLD,12)); b.setBackground(bg); b.setForeground(WHITE); b.setFocusPainted(false); b.setBorderPainted(false); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setBorder(new EmptyBorder(8,16,8,16)); return b; }
}
