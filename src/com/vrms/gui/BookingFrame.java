package com.vrms.gui;

import com.vrms.dao.BookingDAO;
import com.vrms.dao.CustomerDAO;
import com.vrms.dao.VehicleDAO;
import com.vrms.model.Booking;
import com.vrms.model.Customer;
import com.vrms.model.Vehicle;
import com.vrms.util.BillGenerator;
import com.vrms.util.PricingEngine;
import com.vrms.util.Validator;
import com.vrms.util.SessionManager;
import com.vrms.util.VRMSException;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.List;

/**
 * BookingFrame — accessible only to STAFF role.
 * Admin cannot book vehicles for customers (policy).
 * Customers self-book via CustomerDashboard.
 */
public class BookingFrame extends JFrame {

    private JComboBox<String> cmbCustomer, cmbVehicle, cmbVehicleType;
    private JTextField txtFromDate, txtToDate, txtDays, txtRentPerDay, txtTotalRent, txtAdvance, txtBalance;
    private JTextArea txtNotes;
    private JLabel lblVehicleInfo, lblPricing, lblAvailability;
    private JComboBox<String> cmbPayMode;
    private String submitToken = UUID.randomUUID().toString();   // one token per booking attempt (blocks double-submit)
    private CustomerDAO customerDAO;
    private VehicleDAO  vehicleDAO;
    private BookingDAO  bookingDAO;
    private List<Customer> customers;
    private List<Vehicle>  vehicles;

    private static final Color PRIMARY  = new Color(124, 58, 237);
    private static final Color SUCCESS  = new Color(5, 150, 105);
    private static final Color WHITE    = Color.WHITE;
    private static final Color BG       = new Color(248, 250, 252);

    public BookingFrame() {
        // ── ROLE-BASED ACCESS GUARD ─────────────────────────
        try {
            SessionManager.requireRole("STAFF");
        } catch (VRMSException ex) {
            javax.swing.JOptionPane.showMessageDialog(null, ex.getMessage(),
                "Access Denied", javax.swing.JOptionPane.ERROR_MESSAGE);
            dispose();
            return;
        }
        // ────────────────────────────────────────────────────

        customerDAO = new CustomerDAO();
        vehicleDAO  = new VehicleDAO();
        bookingDAO  = new BookingDAO();
        setTitle("Create New Booking - Staff");
        setSize(750, 760);
        setMinimumSize(new Dimension(640, 560));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        initUI();
        loadData();
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(PRIMARY);
        header.setPreferredSize(new Dimension(0, 55));
        header.setBorder(new EmptyBorder(0, 20, 0, 20));
        JLabel title = new JLabel("📅  Create New Booking (Staff Assisted)");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16));
        title.setForeground(WHITE);
        header.add(title, BorderLayout.WEST);

        // Main form panel
        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(WHITE);
        form.setBorder(new EmptyBorder(20, 30, 20, 30));
        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.HORIZONTAL;
        g.insets = new Insets(6, 6, 6, 6);

        // Customer section
        g.gridx=0; g.gridy=0; g.gridwidth=2; form.add(sectionLabel("👤 Customer Details"), g);
        g.gridwidth=1;
        g.gridx=0; g.gridy=1; g.weightx=0.3; form.add(lbl("Select Customer *"), g);
        g.gridx=1; g.gridy=1; g.weightx=0.7;
        cmbCustomer = new JComboBox<>(); style(cmbCustomer); form.add(cmbCustomer, g);

        // Vehicle section
        g.gridx=0; g.gridy=2; g.gridwidth=2; form.add(sectionLabel("🚗 Vehicle Selection"), g);
        g.gridwidth=1;
        g.gridx=0; g.gridy=3; g.weightx=0.3; form.add(lbl("Filter by Type"), g);
        g.gridx=1; g.gridy=3; g.weightx=0.7;
        cmbVehicleType = new JComboBox<>(new String[]{"All","Car","Bike","SUV","Van","Truck"});
        style(cmbVehicleType); form.add(cmbVehicleType, g);

        g.gridx=0; g.gridy=4; form.add(lbl("Select Vehicle *"), g);
        g.gridx=1; g.gridy=4;
        cmbVehicle = new JComboBox<>(); style(cmbVehicle); form.add(cmbVehicle, g);

        g.gridx=0; g.gridy=5; g.gridwidth=2;
        lblVehicleInfo = new JLabel("  Select a vehicle to see details");
        lblVehicleInfo.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        lblVehicleInfo.setForeground(new Color(107, 114, 128));
        lblVehicleInfo.setBorder(new CompoundBorder(BorderFactory.createLineBorder(new Color(203,213,225)),
                new EmptyBorder(8, 10, 8, 10)));
        lblVehicleInfo.setOpaque(true);
        lblVehicleInfo.setBackground(new Color(248, 250, 252));
        form.add(lblVehicleInfo, g);
        g.gridwidth = 1;

        // Dates section
        g.gridx=0; g.gridy=6; g.gridwidth=2; form.add(sectionLabel("📅 Rental Period"), g);
        g.gridwidth=1;
        g.gridx=0; g.gridy=7; form.add(lbl("From Date (YYYY-MM-DD) *"), g);
        g.gridx=1; g.gridy=7; txtFromDate = fld(LocalDate.now().toString()); form.add(txtFromDate, g);
        g.gridx=0; g.gridy=8; form.add(lbl("To Date (YYYY-MM-DD) *"), g);
        g.gridx=1; g.gridy=8; txtToDate = fld(LocalDate.now().plusDays(3).toString()); form.add(txtToDate, g);
        g.gridx=0; g.gridy=9; form.add(lbl("Number of Days (auto)"), g);
        g.gridx=1; g.gridy=9; txtDays = fld("3"); txtDays.setEditable(false); txtDays.setBackground(new Color(243,244,246)); txtDays.setToolTipText("Calculated from the two dates"); form.add(txtDays, g);

        // Billing section
        g.gridx=0; g.gridy=10; g.gridwidth=2; form.add(sectionLabel("💰 Billing"), g);
        g.gridwidth=1;
        g.gridx=0; g.gridy=11; form.add(lbl("Rent Per Day (₹)"), g);
        g.gridx=1; g.gridy=11;
        txtRentPerDay = fld("0"); txtRentPerDay.setEditable(false); txtRentPerDay.setBackground(new Color(243,244,246)); form.add(txtRentPerDay, g);
        g.gridx=0; g.gridy=12; form.add(lbl("Total Rent (₹)"), g);
        g.gridx=1; g.gridy=12;
        txtTotalRent = fld("0"); txtTotalRent.setEditable(false); txtTotalRent.setBackground(new Color(243,244,246)); form.add(txtTotalRent, g);
        g.gridx=0; g.gridy=13; form.add(lbl("Advance Paid (₹) *"), g);
        g.gridx=1; g.gridy=13; txtAdvance = fld("0"); form.add(txtAdvance, g);
        g.gridx=0; g.gridy=14; form.add(lbl("Balance Due (₹)"), g);
        g.gridx=1; g.gridy=14;
        txtBalance = fld("0"); txtBalance.setEditable(false); txtBalance.setBackground(new Color(243,244,246)); form.add(txtBalance, g);
        g.gridx=0; g.gridy=15; form.add(lbl("Notes"), g);
        g.gridx=1; g.gridy=15;
        txtNotes = new JTextArea(2, 20); txtNotes.setFont(new Font("Segoe UI",Font.PLAIN,12));
        form.add(new JScrollPane(txtNotes), g);
        g.gridx=0; g.gridy=16; form.add(lbl("Advance Payment Mode"), g);
        g.gridx=1; g.gridy=16; cmbPayMode = new JComboBox<>(new String[]{"Cash","UPI"}); style(cmbPayMode); form.add(cmbPayMode, g);
        g.gridx=0; g.gridy=17; g.gridwidth=2;
        lblPricing = new JLabel(" ");
        lblPricing.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        lblPricing.setForeground(new Color(71, 85, 105));
        form.add(lblPricing, g);
        g.gridy=18;
        lblAvailability = new JLabel(" ");
        lblAvailability.setFont(new Font("Segoe UI", Font.BOLD, 12));
        form.add(lblAvailability, g);
        g.gridwidth=1;

        // Buttons
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT,12,12));
        btnPanel.setBackground(BG);
        btnPanel.setBorder(new MatteBorder(1,0,0,0,new Color(226,232,240)));

        JButton btnCalc  = btn("🧮 Calculate", new Color(37,99,235));
        JButton btnBook  = btn("✅ Confirm Booking", SUCCESS);
        JButton btnClear = btn("🔁 Clear", new Color(107,114,128));

        btnCalc.addActionListener(e -> calculateRent());
        btnBook.addActionListener(e -> confirmBooking());
        btnClear.addActionListener(e -> clearForm());
        btnPanel.add(btnClear); btnPanel.add(btnCalc); btnPanel.add(btnBook);

        // Listeners
        cmbVehicleType.addActionListener(e -> filterVehicles());
        cmbVehicle.addActionListener(e -> onVehicleSelect());
        KeyAdapter recalc = new KeyAdapter(){ public void keyReleased(KeyEvent e){ calculateRent(); } };
        txtFromDate.addKeyListener(recalc);
        txtToDate.addKeyListener(recalc);
        txtAdvance.addKeyListener(new KeyAdapter(){
            public void keyReleased(KeyEvent e){ updateBalance(); }
        });

        root.add(header, BorderLayout.NORTH);
        root.add(new JScrollPane(form), BorderLayout.CENTER);
        root.add(btnPanel, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void loadData() {
        try {
            customers = customerDAO.getAllCustomers();
            cmbCustomer.removeAllItems();
            for (Customer c : customers)
                cmbCustomer.addItem(c.getCustomerId() + " - " + c.getFullName() + " | " + c.getPhone());
            filterVehicles();
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error loading data: " + ex.getMessage());
        }
    }

    private void filterVehicles() {
        try {
            String type = (String) cmbVehicleType.getSelectedItem();
            // All vehicles are listed: whether one can be booked depends on the chosen DATES (shown below the price),
            // not on whether it happens to be out on rent today.
            if ("All".equals(type)) vehicles = vehicleDAO.getAllVehicles();
            else vehicles = vehicleDAO.getAllVehiclesByType(type);
            cmbVehicle.removeAllItems();
            for (Vehicle v : vehicles)
                cmbVehicle.addItem(v.getVehicleId() + " - " + v.getVehicleName() + " | ₹"+v.getRentPerDay()+"/day");
            onVehicleSelect();
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, ex.getMessage()); }
    }

    private void onVehicleSelect() {
        int idx = cmbVehicle.getSelectedIndex();
        if (idx < 0 || vehicles == null || idx >= vehicles.size()) { lblVehicleInfo.setText("  No vehicle selected"); return; }
        Vehicle v = vehicles.get(idx);
        lblVehicleInfo.setText(String.format("  %s | %s | %s | %d seats | %s | ₹%.2f/day",
            v.getVehicleId(), v.getVehicleName(), v.getVehicleType(),
            v.getSeats(), v.getFuelType(), v.getRentPerDay()));
        txtRentPerDay.setText(String.valueOf(v.getRentPerDay()));
        calculateRent();
    }

    /** Validates the dates, derives the number of days and prices the rental with PricingEngine. */
    private PricingEngine.PriceResult currentPrice() throws VRMSException {
        LocalDate from = Validator.date(txtFromDate.getText(), "Pickup date");
        LocalDate to   = Validator.date(txtToDate.getText(),   "Return date");
        if (from.isBefore(LocalDate.now())) throw new VRMSException("Pickup date cannot be in the past.");
        if (!to.isAfter(from)) throw new VRMSException("Return date must be after the pickup date.");
        int days = (int) ChronoUnit.DAYS.between(from, to);
        SessionManager.validateDays(days);
        txtDays.setText(String.valueOf(days));
        double rent = Double.parseDouble(txtRentPerDay.getText().trim());
        return PricingEngine.calculate(rent, days, from.toString());
    }

    /** Shows whether the selected vehicle is free for the chosen dates (bookings + maintenance), from the database. */
    private void showAvailability() {
        int vi = cmbVehicle.getSelectedIndex();
        if (vi < 0 || vehicles == null || vi >= vehicles.size()) { lblAvailability.setText(" "); return; }
        try {
            LocalDate f = Validator.date(txtFromDate.getText(), "Pickup date");
            LocalDate t = Validator.date(txtToDate.getText(), "Return date");
            String why = vehicleDAO.checkAvailability(vehicles.get(vi).getVehicleId(), f, t);
            lblAvailability.setForeground(why == null ? new Color(5, 150, 105) : new Color(185, 28, 28));
            lblAvailability.setText(why == null ? "✅ Vehicle is free for these dates" : "❌ " + why);
        } catch (VRMSException | SQLException ex) {
            lblAvailability.setText(" ");
        }
    }

    private void calculateRent() {
        try {
            PricingEngine.PriceResult pr = currentPrice();
            txtTotalRent.setText(String.format("%.2f", pr.totalRent));
            lblPricing.setForeground(new Color(71, 85, 105));
            lblPricing.setText(String.format("Base ₹%.2f  +  weekend ₹%.2f  -  long-rental discount ₹%.2f", pr.baseRent, pr.weekendSurcharge, pr.discountAmount));
            showAvailability();
        } catch (VRMSException | NumberFormatException ex) {
            txtTotalRent.setText("0");
            lblPricing.setForeground(new Color(185, 28, 28));
            lblPricing.setText(ex instanceof VRMSException ? ex.getMessage() : "Select a vehicle first.");
            lblAvailability.setText(" ");
        }
        updateBalance();
    }

    private void updateBalance() {
        try {
            double total   = Double.parseDouble(txtTotalRent.getText().trim());
            double advance = Double.parseDouble(txtAdvance.getText().trim().isEmpty() ? "0" : txtAdvance.getText().trim());
            txtBalance.setText(String.format("%.2f", Math.max(0, total - advance)));
        } catch (NumberFormatException ex) { txtBalance.setText("0"); }
    }

    private void confirmBooking() {
        try {
            if (cmbCustomer.getSelectedIndex() < 0) throw new VRMSException("Please select a customer.");
            if (cmbVehicle.getSelectedIndex() < 0)  throw new VRMSException("Please select a vehicle.");

            PricingEngine.PriceResult pr = currentPrice();
            int days = Integer.parseInt(txtDays.getText().trim());
            double totalRent = pr.totalRent;
            double advance   = Validator.parseAmount(txtAdvance.getText().trim().isEmpty() ? "0" : txtAdvance.getText().trim(), "Advance");

            if (advance <= 0) throw new VRMSException("Advance payment is mandatory. Please enter an advance amount.");
            if (advance > totalRent) throw new VRMSException("Advance cannot exceed total rent.");

            double balance = totalRent - advance;
            Customer customer = customers.get(cmbCustomer.getSelectedIndex());
            Vehicle  vehicle  = vehicles.get(cmbVehicle.getSelectedIndex());

            // Availability for these dates is checked (under lock) by bookingDAO.createBooking.

            String summary = String.format(
                "BOOKING SUMMARY\n────────────────────────────\n" +
                "Customer : %s\nVehicle  : %s\n" +
                "Period   : %s to %s (%d days)\n" +
                "Total    : ₹%.2f\nAdvance  : ₹%.2f\nBalance  : ₹%.2f\n" +
                "────────────────────────────\nConfirm booking?",
                customer.getFullName(), vehicle.getVehicleName(),
                txtFromDate.getText(), txtToDate.getText(), days,
                totalRent, advance, balance
            );
            int confirm = JOptionPane.showConfirmDialog(this, summary, "Confirm Booking", JOptionPane.YES_NO_OPTION);
            if (confirm != JOptionPane.YES_OPTION) return;

            Booking b = new Booking();
            b.setCustomerId(customer.getCustomerId());
            b.setVehicleId(vehicle.getVehicleId());
            b.setFromDate(txtFromDate.getText().trim());
            b.setToDate(txtToDate.getText().trim());
            b.setAdvancePaid(advance);
            b.setNotes(txtNotes.getText().trim());

            // One transaction: booking + advance payment + vehicle -> Rented. Price is recomputed server-side.
            String mode = (String) cmbPayMode.getSelectedItem();
            int bookingId = bookingDAO.createBooking(b, mode, submitToken);
            submitToken = UUID.randomUUID().toString();
            JOptionPane.showMessageDialog(this,
                "Booking confirmed! Booking ID: #" + bookingId, "Success", JOptionPane.INFORMATION_MESSAGE);

            Booking saved = null;
            for (Booking x : bookingDAO.getBookingsByCustomer(customer.getCustomerId()))
                if (x.getBookingId() == bookingId) { saved = x; break; }
            if (saved != null) {
                String bill = BillGenerator.generateBill(saved, customer, vehicle);
                JTextArea billArea = new JTextArea(bill);
                billArea.setFont(new Font("Courier New", Font.PLAIN, 12)); billArea.setEditable(false);
                JScrollPane sp = new JScrollPane(billArea);
                sp.setPreferredSize(new Dimension(560, 460));
                JOptionPane.showMessageDialog(this, sp, "Rental Bill", JOptionPane.INFORMATION_MESSAGE);
            }
            clearForm();
            loadData();
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validation Error", JOptionPane.WARNING_MESSAGE);
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Invalid number input. Check the Advance field.");
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void clearForm() {
        txtFromDate.setText(LocalDate.now().toString());
        txtToDate.setText(LocalDate.now().plusDays(3).toString());
        txtDays.setText("3"); txtAdvance.setText("0"); submitToken = UUID.randomUUID().toString();
        txtTotalRent.setText("0"); txtBalance.setText("0"); txtNotes.setText("");
        if (cmbCustomer.getItemCount() > 0) cmbCustomer.setSelectedIndex(0);
        cmbVehicleType.setSelectedIndex(0);
    }

    private JLabel sectionLabel(String t){
        JLabel l=new JLabel(t); l.setFont(new Font("Segoe UI",Font.BOLD,13)); l.setForeground(PRIMARY);
        l.setBorder(new MatteBorder(0,0,1,0,new Color(221,214,254))); return l;
    }
    private JLabel lbl(String t){ JLabel l=new JLabel(t); l.setFont(new Font("Segoe UI",Font.BOLD,12)); return l; }
    private JTextField fld(String val){ JTextField f=new JTextField(val); f.setFont(new Font("Segoe UI",Font.PLAIN,13)); f.setBorder(new CompoundBorder(BorderFactory.createLineBorder(new Color(203,213,225)),new EmptyBorder(4,8,4,8))); return f; }
    private void style(JComboBox<?> c){ c.setFont(new Font("Segoe UI",Font.PLAIN,13)); }
    private JButton btn(String t, Color bg){ JButton b=new JButton(t); b.setFont(new Font("Segoe UI",Font.BOLD,12)); b.setBackground(bg); b.setForeground(WHITE); b.setFocusPainted(false); b.setBorderPainted(false); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setBorder(new EmptyBorder(8,16,8,16)); return b; }
}
