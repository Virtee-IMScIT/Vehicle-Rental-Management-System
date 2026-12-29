package com.vrms.gui;
// Uses Theme design system

import com.vrms.dao.BookingDAO;
import com.vrms.dao.CustomerDAO;
import com.vrms.dao.UserDAO;
import com.vrms.dao.VehicleDAO;
import com.vrms.model.Booking;
import com.vrms.model.Customer;
import com.vrms.model.User;
import com.vrms.model.Vehicle;
import com.vrms.util.BillGenerator;
import com.vrms.util.SessionManager;
import com.vrms.util.VRMSException;
import com.vrms.util.PricingEngine;
import com.vrms.util.PasswordUtil;
import com.vrms.util.Validator;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;
import java.util.List;

public class CustomerDashboard extends JFrame {

    private static final Color PRIMARY  = new Color(30, 58, 138);
    private static final Color GREEN    = new Color(5, 150, 105);
    private static final Color ORANGE   = new Color(234, 88, 12);
    private static final Color WHITE    = Color.WHITE;
    private static final Color BG       = new Color(248, 250, 252);

    // FICTIONAL demo payee details - replace with real ones before any real use
    private static final String ADMIN_UPI_ID    = "demo.rental@example";
    private static final String ADMIN_BANK_NAME = "Demo Bank (fictional)";
    private static final String ADMIN_ACCT_NO   = "000000000000";
    private static final String ADMIN_IFSC      = "DEMO0000000";
    private static final String ADMIN_ACCT_NAME = "VRMS Demo Rentals";

    private JTabbedPane tabs;
    private VehicleDAO  vehicleDAO;
    private BookingDAO  bookingDAO;
    private CustomerDAO customerDAO;
    private UserDAO     userDAO;
    private Customer    currentCustomer;

    // Browse tab
    private JTable vehicleTable;
    private DefaultTableModel vehicleModel;
    private JComboBox<String> cmbTypeFilter;
    private JTextField txtBrowseFrom, txtBrowseTo;     // period used to show availability in the vehicle list

    // My bookings tab
    private JTable bookingTable;
    private DefaultTableModel bookingModel;
    private List<Booking> myBookings;

    public CustomerDashboard() {
        vehicleDAO  = new VehicleDAO();
        bookingDAO  = new BookingDAO();
        customerDAO = new CustomerDAO();
        userDAO     = new UserDAO();

        setTitle("VRMS - Customer Portal");
        setSize(1000, 650);
        setMinimumSize(new Dimension(860, 560));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        // Load customer profile (with email fallback built into DAO)
        try {
            currentCustomer = customerDAO.getCustomerByUserId(SessionManager.getCurrentUser().getId());
        } catch (SQLException ex) {
            currentCustomer = null;
        }

        initUI();

        // If profile still null → offer first-time setup wizard
        if (currentCustomer == null) {
            SwingUtilities.invokeLater(this::showFirstTimeSetup);
        } else {
            loadVehicles();
            loadMyBookings();
        }
    }

    // ═══════════════════════════════════════════════════
    // FIRST-TIME PROFILE SETUP (fixes "profile not set up" error)
    // ═══════════════════════════════════════════════════
    private void showFirstTimeSetup() {
        User u = SessionManager.getCurrentUser();
        JOptionPane.showMessageDialog(this,
            "Welcome " + u.getFullName() + "!\n\n" +
            "Your customer profile needs a few more details.\n" +
            "Please complete your profile to start booking vehicles.",
            "Complete Your Profile", JOptionPane.INFORMATION_MESSAGE);

        JTextField txtPhone   = new JTextField(10);
        JTextField txtAddress = new JTextField(20);
        JTextField txtLicense = new JTextField(20);
        JComboBox<String> cmbIdType = new JComboBox<>(new String[]{"Aadhar","PAN","Passport","Voter ID"});
        JTextField txtIdNo   = new JTextField(20);

        styleSetupField(txtPhone); styleSetupField(txtAddress);
        styleSetupField(txtLicense); styleSetupField(txtIdNo);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(new EmptyBorder(10, 10, 10, 10));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 5, 5, 5);
        int r = 0;
        addSetupRow(form, gbc, r++, "Full Name:", new JLabel(u.getFullName()));
        addSetupRow(form, gbc, r++, "Email:", new JLabel(u.getEmail()));
        addSetupRow(form, gbc, r++, "Phone (10 digits) *:", txtPhone);
        addSetupRow(form, gbc, r++, "Address:", txtAddress);
        addSetupRow(form, gbc, r++, "Driving License No *:", txtLicense);
        addSetupRow(form, gbc, r++, "ID Proof Type:", cmbIdType);
        addSetupRow(form, gbc, r++, "ID Proof Number:", txtIdNo);

        while (true) {
            int res = JOptionPane.showConfirmDialog(this, form,
                "Complete Your Profile", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res != JOptionPane.OK_OPTION) {
                JOptionPane.showMessageDialog(this,
                    "You can complete your profile later via 'Edit Profile'.\nSome features will be unavailable until profile is complete.");
                loadVehicles();
                return;
            }

            String phone   = txtPhone.getText().trim();
            String address = txtAddress.getText().trim();
            String license = txtLicense.getText().trim();
            String idNo    = txtIdNo.getText().trim();

            if (!phone.matches("\\d{10}")) {
                JOptionPane.showMessageDialog(this, "Phone must be exactly 10 digits.", "Validation", JOptionPane.WARNING_MESSAGE);
                continue;
            }
            if (license.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Driving License is required.", "Validation", JOptionPane.WARNING_MESSAGE);
                continue;
            }

            try {
                if (customerDAO.licenseExists(license)) {
                    JOptionPane.showMessageDialog(this, "This license number is already registered!", "Validation", JOptionPane.WARNING_MESSAGE);
                    continue;
                }
                Customer c = new Customer();
                c.setFullName(u.getFullName());
                c.setEmail(u.getEmail());
                c.setPhone(phone);
                c.setAddress(address);
                c.setLicenseNo(license);
                c.setIdProofType((String) cmbIdType.getSelectedItem());
                c.setIdProofNo(idNo);
                customerDAO.addCustomerWithUserId(c, u.getId());
                currentCustomer = customerDAO.getCustomerByUserId(u.getId());
                JOptionPane.showMessageDialog(this, "✅ Profile created successfully! You can now book vehicles.", "Success", JOptionPane.INFORMATION_MESSAGE);
                loadVehicles();
                loadMyBookings();
                return;
            } catch (VRMSException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Validation", JOptionPane.WARNING_MESSAGE);
            } catch (SQLException ex) {
                JOptionPane.showMessageDialog(this, "Error saving profile:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void styleSetupField(JTextField f) {
        f.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        f.setBorder(new CompoundBorder(BorderFactory.createLineBorder(new Color(203,213,225)), new EmptyBorder(4,8,4,8)));
    }

    private void addSetupRow(JPanel p, GridBagConstraints gbc, int row, String label, JComponent comp) {
        gbc.gridx=0; gbc.gridy=row; gbc.weightx=0.35; p.add(new JLabel(label), gbc);
        gbc.gridx=1; gbc.weightx=0.65; p.add(comp, gbc);
    }

    // ═══════════════════════════════════════════════════
    // MAIN UI
    // ═══════════════════════════════════════════════════
    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        // Top bar
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(PRIMARY);
        topBar.setPreferredSize(new Dimension(0, 55));
        topBar.setBorder(new EmptyBorder(0, 20, 0, 20));

        JLabel appTitle = new JLabel("🚗  Vehicle Rental - Customer Portal");
        appTitle.setFont(Theme.F_TITLE);
        appTitle.setForeground(WHITE);

        JPanel rightBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 12));
        rightBar.setBackground(PRIMARY);

        String name = SessionManager.getCurrentUser().getFullName();
        JLabel lblUser = new JLabel("👤 " + name + "  |  CUSTOMER");
        lblUser.setFont(Theme.F_BODY);
        lblUser.setForeground(new Color(200, 215, 245));

        JButton btnProfile     = makeBtn("My Profile", new Color(37, 99, 235));
        JButton btnEditProfile = makeBtn("✏ Edit Profile", new Color(124, 58, 237));
        JButton btnLogout      = makeBtn("Logout", ORANGE);

        btnProfile.addActionListener(e -> showProfile());
        btnEditProfile.addActionListener(e -> editProfile());
        btnLogout.addActionListener(e -> {
            int c = JOptionPane.showConfirmDialog(this, "Logout?", "Confirm", JOptionPane.YES_NO_OPTION);
            if (c == JOptionPane.YES_OPTION) {
                SessionManager.logout();
                new LoginFrame().setVisible(true);
                dispose();
            }
        });

        rightBar.add(lblUser); rightBar.add(btnProfile); rightBar.add(btnEditProfile); rightBar.add(btnLogout);
        topBar.add(appTitle, BorderLayout.WEST);
        topBar.add(rightBar, BorderLayout.EAST);

        // Tabs
        tabs = new JTabbedPane();
        tabs.setFont(Theme.F_SUBHEAD);
        tabs.addTab("🚗  Browse & Book Vehicles", buildBrowseTab());
        tabs.addTab("📋  My Bookings",             buildMyBookingsTab());
        tabs.addTab("💰  My Bills",                buildBillsTab());

        root.add(topBar, BorderLayout.NORTH);
        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);
    }

    // ═══════════════════════════════════════════════════
    // TAB 1 — Browse & Book
    // ═══════════════════════════════════════════════════
    private JPanel buildBrowseTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BG);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        toolbar.setBackground(WHITE);
        toolbar.setBorder(new MatteBorder(0, 0, 1, 0, new Color(226, 232, 240)));

        cmbTypeFilter = new JComboBox<>(new String[]{"All","Car","Bike","SUV","Van","Truck"});
        cmbTypeFilter.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        JButton btnFilter  = makeBtn("🔍 Filter", PRIMARY);
        JButton btnBook    = makeBtn("📅 Book Selected Vehicle", GREEN);
        JButton btnRefresh = makeBtn("🔄 Refresh", new Color(107, 114, 128));

        txtBrowseFrom = new JTextField(LocalDate.now().toString(), 9);
        txtBrowseTo   = new JTextField(LocalDate.now().plusDays(3).toString(), 9);
        txtBrowseFrom.setToolTipText("Pickup date (YYYY-MM-DD)"); txtBrowseTo.setToolTipText("Return date (YYYY-MM-DD)");

        toolbar.add(new JLabel("Vehicle Type: ")); toolbar.add(cmbTypeFilter);
        toolbar.add(new JLabel("  From: ")); toolbar.add(txtBrowseFrom);
        toolbar.add(new JLabel("To: "));     toolbar.add(txtBrowseTo);
        toolbar.add(btnFilter); toolbar.add(btnBook); toolbar.add(btnRefresh);

        String[] cols = {"Vehicle ID","Name","Type","Brand","Model","Year","Fuel","Seats","Rent/Day (₹)","Availability (for dates)"};
        vehicleModel = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        vehicleTable = new JTable(vehicleModel);
        styleTable(vehicleTable, GREEN);

        JLabel infoLabel = new JLabel("  ℹ Enter your pickup/return dates, press Filter, then select a vehicle marked Available and click 'Book Selected Vehicle'. An advance payment is required.");
        infoLabel.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        infoLabel.setForeground(new Color(107, 114, 128));
        infoLabel.setBorder(new EmptyBorder(6, 12, 6, 12));
        infoLabel.setBackground(new Color(240, 253, 244)); infoLabel.setOpaque(true);

        // Color-coded status column (col index 9)
        vehicleTable.getColumnModel().getColumn(9).setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            public java.awt.Component getTableCellRendererComponent(javax.swing.JTable t, Object val, boolean sel, boolean foc, int r, int c) {
                javax.swing.JLabel l = (javax.swing.JLabel) super.getTableCellRendererComponent(t, val, sel, foc, r, c);
                String v = val != null ? val.toString() : "";
                switch (v) {
                    case "Available":    l.setForeground(new java.awt.Color(5, 150, 105));  l.setText("✅ Available"); break;
                    case "Reserved":     l.setForeground(new java.awt.Color(59, 130, 246)); l.setText("🔵 Reserved"); break;
                    case "Maintenance":  l.setForeground(new java.awt.Color(245, 158, 11)); l.setText("🔧 Maintenance"); break;
                    default: l.setForeground(java.awt.Color.GRAY);
                }
                l.setFont(l.getFont().deriveFont(java.awt.Font.BOLD));
                l.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
                return l;
            }
        });

        btnFilter.addActionListener(e -> loadVehicles());
        btnRefresh.addActionListener(e -> {
            cmbTypeFilter.setSelectedIndex(0);
            txtBrowseFrom.setText(LocalDate.now().toString());
            txtBrowseTo.setText(LocalDate.now().plusDays(3).toString());
            loadVehicles();
        });
        btnBook.addActionListener(e -> openBookingDialog());

        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(new JScrollPane(vehicleTable), BorderLayout.CENTER);
        panel.add(infoLabel, BorderLayout.SOUTH);
        return panel;
    }

    /** Fills the list with every vehicle and its availability for the chosen period (from real booking/maintenance dates). */
    private void loadVehicles() {
        try {
            String type = (String) cmbTypeFilter.getSelectedItem();
            List<VehicleDAO.VehicleAvailability> list =
                    vehicleDAO.getVehicleAvailability(txtBrowseFrom.getText().trim(), txtBrowseTo.getText().trim());
            vehicleModel.setRowCount(0);
            for (VehicleDAO.VehicleAvailability va : list) {
                Vehicle v = va.vehicle;
                if (!"All".equals(type) && !type.equals(v.getVehicleType())) continue;
                String availability = va.bookable ? "Available"
                        : (va.note != null && va.note.contains("reserved")) ? "Reserved" : "Maintenance";
                vehicleModel.addRow(new Object[]{
                    v.getVehicleId(), v.getVehicleName(), v.getVehicleType(),
                    v.getBrand(), v.getModel(), v.getYear(),
                    v.getFuelType(), v.getSeats(), "₹" + v.getRentPerDay(),
                    availability
                });
            }
            if (vehicleModel.getRowCount() == 0)
                vehicleModel.addRow(new Object[]{"", "No vehicles found for this filter.", "", "", "", "", "", "", "", ""});
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Check the dates", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error loading vehicles:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openBookingDialog() {
        // If profile not set up, trigger setup wizard first
        if (currentCustomer == null) {
            int ans = JOptionPane.showConfirmDialog(this,
                "Your profile is not complete yet.\nWould you like to set it up now to enable booking?",
                "Setup Required", JOptionPane.YES_NO_OPTION);
            if (ans == JOptionPane.YES_OPTION) showFirstTimeSetup();
            return;
        }

        int row = vehicleTable.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Please select a vehicle from the list first.", "No Vehicle Selected", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String vehicleId   = (String) vehicleModel.getValueAt(row, 0);
        String vehicleName = (String) vehicleModel.getValueAt(row, 1);
        if (vehicleId == null || vehicleId.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please select a vehicle from the list first.", "No Vehicle Selected", JOptionPane.WARNING_MESSAGE);
            return;
        }

        try {
            Vehicle vehicle = vehicleDAO.getVehicleById(vehicleId);
            if (vehicle == null) return;

            // Booking form
            JTextField txtFrom    = new JTextField(txtBrowseFrom.getText().trim(), 14);
            JTextField txtTo      = new JTextField(txtBrowseTo.getText().trim(), 14);
            JLabel     lblAvail   = new JLabel(" ");
            lblAvail.setFont(new Font("Segoe UI", Font.BOLD, 12));
            JLabel     lblDays    = new JLabel("3");
            JLabel     lblTotal   = new JLabel("₹ " + (vehicle.getRentPerDay() * 3));
            lblTotal.setFont(Theme.F_HEADING);
            lblTotal.setForeground(GREEN);

            JTextField txtAdvance = new JTextField("0", 8);
            JComboBox<String> cmbPayMode = new JComboBox<>(new String[]{"Cash", "UPI"});
            cmbPayMode.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            JLabel lblPayInstr = new JLabel(getCashInstructions());
            lblPayInstr.setFont(new Font("Segoe UI", Font.PLAIN, 11));

            cmbPayMode.addActionListener(ev -> {
                if ("UPI".equals(cmbPayMode.getSelectedItem()))
                    lblPayInstr.setText("<html><b>UPI (demo):</b> " + ADMIN_UPI_ID + " | " + ADMIN_ACCT_NAME + "</html>");
                else
                    lblPayInstr.setText(getCashInstructions());
            });

            KeyAdapter recalc = new KeyAdapter() {
                public void keyReleased(KeyEvent e) {
                    try {
                        LocalDate f = Validator.date(txtFrom.getText(), "Pickup date");
                        LocalDate t = Validator.date(txtTo.getText(), "Return date");
                        if (!t.isAfter(f)) throw new VRMSException("Return date must be after pickup.");
                        int d = (int) ChronoUnit.DAYS.between(f, t);
                        SessionManager.validateDays(d);
                        lblDays.setText(String.valueOf(d));
                        PricingEngine.PriceResult pr = PricingEngine.calculate(vehicle.getRentPerDay(), d, f.toString());
                        String hint = "";
                        if (pr.weekendSurcharge > 0) hint += " (+₹" + String.format("%.0f", pr.weekendSurcharge) + " weekend)";
                        if (pr.discountAmount   > 0) hint += " (-" + String.format("%.0f", PricingEngine.LONG_RENTAL_DISCOUNT_PCT) + "% long rental)";
                        lblTotal.setText("₹ " + String.format("%.2f", pr.totalRent) + hint);
                        String why = vehicleDAO.checkAvailability(vehicleId, f, t);
                        lblAvail.setForeground(why == null ? GREEN : new Color(185, 28, 28));
                        lblAvail.setText(why == null ? "✅ Available for these dates" : "❌ " + why);
                    } catch (VRMSException ex) {
                        lblDays.setText("—"); lblTotal.setText("—");
                        lblAvail.setForeground(new Color(185, 28, 28)); lblAvail.setText(ex.getMessage());
                    } catch (SQLException ex) {
                        lblAvail.setForeground(new Color(185, 28, 28)); lblAvail.setText("Could not check availability.");
                    }
                }
            };
            txtFrom.addKeyListener(recalc);
            txtTo.addKeyListener(recalc);

            JPanel form = new JPanel(new GridBagLayout());
            form.setBorder(new EmptyBorder(10, 10, 10, 10));
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.fill = GridBagConstraints.HORIZONTAL;
            gbc.insets = new Insets(5, 5, 5, 5);
            int r2 = 0;
            addRow(form, gbc, r2++, "Vehicle:", new JLabel(vehicleName + "  |  ₹" + vehicle.getRentPerDay() + " / day"));
            addRow(form, gbc, r2++, "From Date (YYYY-MM-DD):", txtFrom);
            addRow(form, gbc, r2++, "To Date (YYYY-MM-DD):", txtTo);
            addRow(form, gbc, r2++, "Number of Days:", lblDays);
            addRow(form, gbc, r2++, "Total Rent:", lblTotal);
            addRow(form, gbc, r2++, "Availability:", lblAvail);
            recalc.keyReleased(null);          // show days, price and availability for the pre-filled dates
            gbc.gridx=0; gbc.gridy=r2++; gbc.gridwidth=2;
            form.add(new JSeparator(), gbc); gbc.gridwidth=1;
            gbc.gridx=0; gbc.gridy=r2++; gbc.gridwidth=2;
            JLabel advNote = new JLabel("<html><b style='color:#b91c1c'>An advance amount is required to confirm the booking.</b><br>" +
                    "<span style='color:#475569'>Demo system: your payment is recorded as <i>awaiting verification</i> until staff confirm it.</span></html>");
            form.add(advNote, gbc); gbc.gridwidth=1;
            addRow(form, gbc, r2++, "Advance Amount (₹) *:", txtAdvance);
            addRow(form, gbc, r2++, "Payment Mode *:", cmbPayMode);
            gbc.gridx=0; gbc.gridy=r2; gbc.gridwidth=2;
            form.add(lblPayInstr, gbc);

            JScrollPane formScroll = new JScrollPane(form);
            formScroll.setBorder(null);
            int result = JOptionPane.showConfirmDialog(this, formScroll,
                "Book: " + vehicleName, JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) return;

            // Validate (the DAO validates again and recalculates the price - the GUI numbers are only a preview)
            LocalDate fromD = Validator.date(txtFrom.getText(), "Pickup date");
            LocalDate toD   = Validator.date(txtTo.getText(), "Return date");
            if (fromD.isBefore(LocalDate.now())) throw new VRMSException("Pickup date cannot be in the past.");
            if (!toD.isAfter(fromD)) throw new VRMSException("Return date must be after the pickup date.");
            int days = (int) ChronoUnit.DAYS.between(fromD, toD);
            SessionManager.validateDays(days);

            PricingEngine.PriceResult pr = PricingEngine.calculate(vehicle.getRentPerDay(), days, fromD.toString());
            double totalRent = pr.totalRent;
            String pricingNote = PricingEngine.buildBreakdown(pr);
            double advance = Validator.parseAmount(txtAdvance.getText().trim(), "Advance amount");

            if (advance <= 0) {
                JOptionPane.showMessageDialog(this,
                    "An advance payment is required.\nPlease enter an amount greater than ₹0.",
                    "Advance Required", JOptionPane.WARNING_MESSAGE); return;
            }
            if (advance > totalRent) {
                JOptionPane.showMessageDialog(this,
                    "Advance cannot exceed total rent (₹" + String.format("%.2f", totalRent) + ").",
                    "Invalid Amount", JOptionPane.WARNING_MESSAGE); return;
            }

            String payMode = (String) cmbPayMode.getSelectedItem();

            // Payment step (DEMONSTRATION - nothing is charged and nothing is verified here)
            if ("UPI".equals(payMode)) {
                UpiQrDialog qr = new UpiQrDialog(this, ADMIN_UPI_ID, ADMIN_ACCT_NAME, advance, "Advance for " + vehicleName);
                qr.setVisible(true);
                if (!qr.isDeclared()) return;
            } else {
                JTextArea cashArea = new JTextArea(String.format(Locale.ENGLISH,
                    "CASH / BANK TRANSFER (DEMO DETAILS)\n==================================\nBank  : %s\nA/C   : %s\nIFSC  : %s\nName  : %s\nAmt   : Rs.%.2f\n\n" +
                    "These are fictional demo details.\nYour advance is recorded as awaiting verification\nuntil staff confirm they received it.",
                    ADMIN_BANK_NAME, ADMIN_ACCT_NO, ADMIN_IFSC, ADMIN_ACCT_NAME, advance));
                cashArea.setFont(new Font("Courier New", Font.PLAIN, 12)); cashArea.setEditable(false);
                int confirm = JOptionPane.showConfirmDialog(this, cashArea,
                    "Payment Details", JOptionPane.OK_CANCEL_OPTION, JOptionPane.INFORMATION_MESSAGE);
                if (confirm != JOptionPane.OK_OPTION) return;
            }

            // Final confirmation
            String summary = String.format(Locale.ENGLISH,
                "BOOKING CONFIRMATION\n--------------------\nVehicle  : %s\nFrom     : %s\nTo       : %s\nDays     : %d\nTotal    : Rs.%.2f\n" +
                "Advance  : Rs.%.2f via %s (awaiting staff verification)\n--------------------\nConfirm booking?",
                vehicleName, fromD, toD, days, totalRent, advance, payMode);
            if (JOptionPane.showConfirmDialog(this, summary, "Confirm Booking", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;

            Booking b = new Booking();
            b.setCustomerId(currentCustomer.getCustomerId());
            b.setVehicleId(vehicleId);
            b.setFromDate(fromD.toString());
            b.setToDate(toD.toString());
            b.setAdvancePaid(advance);
            b.setNotes("Self-booked | " + pricingNote.replace("\n", " "));

            // One transaction in the DAO: booking + advance record + vehicle status. Price is recalculated there.
            int bookingId = bookingDAO.createBooking(b, payMode, UUID.randomUUID().toString());
            JOptionPane.showMessageDialog(this,
                "Booking confirmed! ID: #" + bookingId + "\nAdvance of ₹" + String.format("%.2f", advance) + " (" + payMode +
                ") is recorded and awaiting staff verification.",
                "Booking Successful", JOptionPane.INFORMATION_MESSAGE);
            for (Booking x : bookingDAO.getBookingsByCustomer(currentCustomer.getCustomerId())) {
                if (x.getBookingId() == bookingId) {
                    JTextArea billArea = new JTextArea(BillGenerator.generateBill(x, currentCustomer, vehicle));
                    billArea.setFont(new Font("Courier New", Font.PLAIN, 12)); billArea.setEditable(false);
                    JScrollPane sp = new JScrollPane(billArea);
                    sp.setPreferredSize(new Dimension(580, 460));
                    JOptionPane.showMessageDialog(this, sp, "Your Rental Bill", JOptionPane.INFORMATION_MESSAGE);
                    break;
                }
            }
            loadVehicles(); loadMyBookings();
            tabs.setSelectedIndex(1);
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validation Error", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private String getCashInstructions() {
        return "<html><b>Cash/Bank (demo):</b> " + ADMIN_BANK_NAME + " | A/C: " + ADMIN_ACCT_NO + " | IFSC: " + ADMIN_IFSC + "</html>";
    }

    private void addRow(JPanel p, GridBagConstraints gbc, int row, String label, JComponent comp) {
        gbc.gridx=0; gbc.gridy=row; gbc.weightx=0.35; p.add(new JLabel(label), gbc);
        gbc.gridx=1; gbc.weightx=0.65; p.add(comp, gbc);
    }

    // ═══════════════════════════════════════════════════
    // TAB 2 — My Bookings
    // ═══════════════════════════════════════════════════
    private JPanel buildMyBookingsTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BG);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        toolbar.setBackground(WHITE);
        JButton btnRefresh = makeBtn("🔄 Refresh", PRIMARY);
        JButton btnBill    = makeBtn("🧾 View Bill", GREEN);
        JButton btnCancel  = makeBtn("❌ Cancel Booking", new Color(220, 38, 38));
        toolbar.add(btnRefresh); toolbar.add(btnBill); toolbar.add(btnCancel);

        String[] cols = {"Booking ID","Vehicle","Type","From","To","Days","Total (₹)","Advance (₹)","Balance (₹)","Status","Date"};
        bookingModel = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        bookingTable = new JTable(bookingModel);
        styleTable(bookingTable, PRIMARY);
        // Color status column
        bookingTable.getColumnModel().getColumn(9).setCellRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel, boolean foc, int r, int c) {
                Component comp = super.getTableCellRendererComponent(t, val, sel, foc, r, c);
                String v = val != null ? val.toString() : "";
                switch (v) {
                    case "Confirmed": comp.setForeground(new Color(37,99,235)); break;
                    case "Completed": comp.setForeground(GREEN); break;
                    case "Cancelled": comp.setForeground(new Color(220,38,38)); break;
                    default: comp.setForeground(Color.GRAY);
                }
                ((JLabel)comp).setFont(((JLabel)comp).getFont().deriveFont(Font.BOLD));
                ((JLabel)comp).setHorizontalAlignment(SwingConstants.CENTER);
                return comp;
            }
        });

        btnRefresh.addActionListener(e -> loadMyBookings());
        btnBill.addActionListener(e -> viewMyBill());
        btnCancel.addActionListener(e -> cancelMyBooking());

        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(new JScrollPane(bookingTable), BorderLayout.CENTER);
        return panel;
    }

    private void loadMyBookings() {
        if (currentCustomer == null) return;
        try {
            bookingModel.setRowCount(0);
            myBookings = bookingDAO.getBookingsByCustomer(currentCustomer.getCustomerId());
            for (Booking b : myBookings) {
                bookingModel.addRow(new Object[]{
                    b.getBookingId(), b.getVehicleName(), b.getVehicleType(),
                    b.getFromDate(), b.getToDate(), b.getNumDays(),
                    String.format("%.2f", b.getTotalRent()),
                    String.format("%.2f", b.getAdvancePaid()),
                    String.format("%.2f", b.getBalanceDue()),
                    b.getStatus(), b.getBookingDate()
                });
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage());
        }
    }

    private void viewMyBill() {
        int row = bookingTable.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, "Select a booking."); return; }
        Booking b = myBookings.get(bookingTable.convertRowIndexToModel(row));
        try {
            Vehicle v = vehicleDAO.getVehicleById(b.getVehicleId());
            if (v == null) return;
            String bill = BillGenerator.generateBill(b, currentCustomer, v);
            JTextArea area = new JTextArea(bill);
            area.setFont(new Font("Courier New", Font.PLAIN, 12)); area.setEditable(false);
            JOptionPane.showMessageDialog(this, new JScrollPane(area), "Bill #" + b.getBookingId(), JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage()); }
    }

    private void cancelMyBooking() {
        int row = bookingTable.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, "Please select a booking first.", "No selection", JOptionPane.INFORMATION_MESSAGE); return; }
        Booking b = myBookings.get(bookingTable.convertRowIndexToModel(row));
        if (!"Confirmed".equals(b.getStatus()) && !"Pending".equals(b.getStatus())) {
            JOptionPane.showMessageDialog(this, "Only Confirmed/Pending bookings can be cancelled.", "Not allowed", JOptionPane.WARNING_MESSAGE); return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
            "Cancel Booking #" + b.getBookingId() + "?\nThis cannot be undone.\n\n" +
            "This demo system does not process refunds. Please settle any advance already paid with the rental staff.",
            "Confirm Cancellation", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm == JOptionPane.YES_OPTION) {
            try {
                bookingDAO.cancelBooking(b.getBookingId());      // ownership + state checked in the DAO
                JOptionPane.showMessageDialog(this, "Booking #" + b.getBookingId() + " cancelled.", "Cancelled", JOptionPane.INFORMATION_MESSAGE);
                loadMyBookings(); loadVehicles();
            } catch (VRMSException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot cancel", JOptionPane.WARNING_MESSAGE);
            } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE); }
        }
    }

    // ═══════════════════════════════════════════════════
    // TAB 3 — My Bills
    // ═══════════════════════════════════════════════════
    private JPanel buildBillsTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BG);

        JPanel top = new JPanel(); top.setBackground(WHITE);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setBorder(new EmptyBorder(15, 25, 10, 25));

        JLabel heading = new JLabel("Your Billing Summary", SwingConstants.CENTER);
        heading.setFont(Theme.F_HEADING); heading.setForeground(PRIMARY);
        heading.setAlignmentX(Component.CENTER_ALIGNMENT);

        JButton btnLoad = makeBtn("🔄 Load My Summary", PRIMARY);
        btnLoad.setAlignmentX(Component.CENTER_ALIGNMENT);

        JTextArea area = new JTextArea(16, 55);
        area.setText("Press 'Load My Summary' to see your bookings and payments.");
        area.setFont(new Font("Courier New", Font.PLAIN, 12)); area.setEditable(false);

        btnLoad.addActionListener(e -> {
            if (currentCustomer == null) { area.setText("Complete your profile first."); return; }
            try {
                List<Booking> bList = bookingDAO.getBookingsByCustomer(currentCustomer.getCustomerId());
                double totalSpent = bList.stream().filter(b -> !"Cancelled".equals(b.getStatus())).mapToDouble(Booking::getTotalRent).sum();
                double totalPaid  = bList.stream().filter(b -> !"Cancelled".equals(b.getStatus())).mapToDouble(Booking::getPaidTotal).sum();
                double totalPending = bList.stream().filter(b -> !"Cancelled".equals(b.getStatus()))
                        .mapToDouble(b -> Math.max(0, b.getDeclaredTotal() - b.getPaidTotal())).sum();
                double totalDue   = bList.stream().filter(b -> "Confirmed".equals(b.getStatus())).mapToDouble(Booking::getBalanceDue).sum();
                long active    = bList.stream().filter(b -> "Confirmed".equals(b.getStatus())).count();
                long completed = bList.stream().filter(b -> "Completed".equals(b.getStatus())).count();

                StringBuilder sb = new StringBuilder();
                sb.append("=".repeat(52)).append("\n");
                sb.append("  BILLING SUMMARY: ").append(currentCustomer.getFullName()).append("\n");
                sb.append("=".repeat(52)).append("\n\n");
                sb.append(String.format("  Total Bookings  : %d\n", bList.size()));
                sb.append(String.format("  Active          : %d\n", active));
                sb.append(String.format("  Completed       : %d\n\n", completed));
                sb.append(String.format("  Total Amount    : ₹%.2f\n", totalSpent));
                sb.append(String.format("  Paid (verified) : ₹%.2f\n", totalPaid));
                sb.append(String.format("  Awaiting verify : ₹%.2f\n", totalPending));
                sb.append(String.format("  Balance Due     : ₹%.2f\n\n", totalDue));
                sb.append("-".repeat(52)).append("\n  BOOKING HISTORY\n").append("-".repeat(52)).append("\n");
                for (Booking b : bList)
                    sb.append(String.format("  #%-5d | %-18s | %-10s | ₹%-8.2f | %s\n",
                        b.getBookingId(), b.getVehicleName(), b.getFromDate(), b.getTotalRent(), b.getStatus()));
                area.setText(sb.toString());
            } catch (SQLException ex) { area.setText("Error: " + ex.getMessage()); }
        });

        top.add(heading); top.add(Box.createVerticalStrut(10)); top.add(btnLoad);
        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(area), BorderLayout.CENTER);
        return panel;
    }

    // ═══════════════════════════════════════════════════
    // Profile — View
    // ═══════════════════════════════════════════════════
    private void showProfile() {
        if (currentCustomer == null) {
            JOptionPane.showMessageDialog(this, "Profile not complete. Please use 'Edit Profile' to set it up.");
            showFirstTimeSetup(); return;
        }
        String info = String.format(
            "══════════════════════════════\n   MY PROFILE\n══════════════════════════════\n" +
            "  Name     : %s\n  Username : %s\n  Email    : %s\n  Phone    : %s\n" +
            "  License  : %s\n  Address  : %s\n══════════════════════════════",
            currentCustomer.getFullName(), SessionManager.getCurrentUser().getUsername(),
            currentCustomer.getEmail(), currentCustomer.getPhone(),
            currentCustomer.getLicenseNo(), currentCustomer.getAddress());
        JTextArea area = new JTextArea(info);
        area.setFont(new Font("Courier New", Font.PLAIN, 13)); area.setEditable(false);
        JOptionPane.showMessageDialog(this, area, "My Profile", JOptionPane.INFORMATION_MESSAGE);
    }

    // ═══════════════════════════════════════════════════
    // Profile — Edit/Update
    // ═══════════════════════════════════════════════════
    private void editProfile() {
        if (currentCustomer == null) { showFirstTimeSetup(); return; }

        JTextField txtName    = new JTextField(currentCustomer.getFullName(), 20);
        JTextField txtEmail   = new JTextField(currentCustomer.getEmail(), 20);
        JTextField txtPhone   = new JTextField(currentCustomer.getPhone(), 12);
        JTextField txtAddress = new JTextField(currentCustomer.getAddress() != null ? currentCustomer.getAddress() : "", 25);
        JTextField txtLicense = new JTextField(currentCustomer.getLicenseNo(), 20);
        JPasswordField txtCurPass  = new JPasswordField(16);
        JPasswordField txtNewPass  = new JPasswordField(16);
        JPasswordField txtConfPass = new JPasswordField(16);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(new EmptyBorder(10, 10, 10, 10));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL; gbc.insets = new Insets(5, 5, 5, 5);
        int r = 0;
        addRow(form, gbc, r++, "Full Name *:", txtName);
        addRow(form, gbc, r++, "Email *:", txtEmail);
        addRow(form, gbc, r++, "Phone (10 digits) *:", txtPhone);
        addRow(form, gbc, r++, "Address:", txtAddress);
        addRow(form, gbc, r++, "License No *:", txtLicense);
        gbc.gridx=0; gbc.gridy=r++; gbc.gridwidth=2;
        form.add(new JLabel("── Change Password (leave blank to keep current) ──"), gbc);
        gbc.gridwidth=1;
        addRow(form, gbc, r++, "Current Password:", txtCurPass);
        addRow(form, gbc, r++, "New Password (min 8, letters+digits):", txtNewPass);
        addRow(form, gbc, r++, "Confirm Password:", txtConfPass);

        int res = JOptionPane.showConfirmDialog(this, new JScrollPane(form),
            "✏  Edit My Profile", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res != JOptionPane.OK_OPTION) return;

        char[] curPass  = txtCurPass.getPassword();
        char[] newPass  = txtNewPass.getPassword();
        char[] confPass = txtConfPass.getPassword();
        try {
            // Work on a copy so a rejected save never leaves half-edited data on screen.
            Customer edited = new Customer();
            edited.setCustomerId(currentCustomer.getCustomerId());
            edited.setFullName(txtName.getText().trim());
            edited.setEmail(txtEmail.getText().trim());
            edited.setPhone(txtPhone.getText().trim());
            edited.setAddress(txtAddress.getText().trim());
            edited.setLicenseNo(txtLicense.getText().trim());
            edited.setIdProofType(currentCustomer.getIdProofType());
            edited.setIdProofNo(currentCustomer.getIdProofNo());

            boolean changePw = newPass.length > 0;
            if (changePw) {
                if (!java.util.Arrays.equals(newPass, confPass)) throw new VRMSException("New passwords do not match!");
                if (curPass.length == 0) throw new VRMSException("Enter your current password to set a new one.");
                PasswordUtil.validateNewPassword(newPass);
            }

            customerDAO.updateCustomer(edited);       // ownership checked in the DAO; also syncs the login email/name
            currentCustomer = customerDAO.getCustomerByUserId(SessionManager.getCurrentUser().getId());

            if (changePw) userDAO.changeOwnPassword(curPass, newPass);

            JOptionPane.showMessageDialog(this, changePw ? "Profile and password updated." : "Profile updated successfully.",
                    "Success", JOptionPane.INFORMATION_MESSAGE);
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Please check your input", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        } finally {
            PasswordUtil.wipe(curPass); PasswordUtil.wipe(newPass); PasswordUtil.wipe(confPass);
        }
    }

    private JButton makeBtn(String t, Color bg) {
        JButton b = new JButton(t);
        b.setFont(Theme.F_BTN); b.setBackground(bg); b.setForeground(WHITE);
        b.setFocusPainted(false); b.setBorderPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(new EmptyBorder(6, 12, 6, 12)); return b;
    }

    private void styleTable(JTable t, Color hColor) {
        t.setRowHeight(28); t.setFont(Theme.F_BODY);
        t.getTableHeader().setFont(Theme.F_BTN);
        t.getTableHeader().setBackground(hColor); t.getTableHeader().setForeground(WHITE);
        t.setSelectionBackground(new Color(219, 234, 254));
        t.setGridColor(new Color(226, 232, 240));
    }
}
