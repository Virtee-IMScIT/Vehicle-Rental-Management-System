package com.vrms.gui;
import com.vrms.util.SessionManager;
import com.vrms.util.VRMSException;

import com.vrms.dao.BookingDAO;
import com.vrms.dao.CustomerDAO;
import com.vrms.dao.VehicleDAO;
import com.vrms.model.Booking;
import com.vrms.model.Customer;
import com.vrms.model.Vehicle;
import com.vrms.util.BillGenerator;
import com.vrms.util.PricingEngine;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public class ViewBookingsFrame extends JFrame {

    private JTable table;
    private DefaultTableModel tableModel;
    private BookingDAO  bookingDAO;
    private CustomerDAO customerDAO;
    private VehicleDAO  vehicleDAO;
    private List<Booking> bookings;
    private JComboBox<String> cmbFilter;

    private static final Color PRIMARY = new Color(217, 119, 6);
    private static final Color WHITE   = Color.WHITE;
    private static final Color BG      = Theme.PAGE_BG;

    public ViewBookingsFrame() {
        // ── ROLE-BASED ACCESS GUARD ─────────────────────────
        try {
            SessionManager.requireRole("ADMIN", "STAFF");
        } catch (VRMSException ex) {
            javax.swing.JOptionPane.showMessageDialog(null, ex.getMessage(),
                "Access Denied", javax.swing.JOptionPane.ERROR_MESSAGE);
            dispose();
            return;
        }
        // ────────────────────────────────────────────────────

        bookingDAO  = new BookingDAO();
        customerDAO = new CustomerDAO();
        vehicleDAO  = new VehicleDAO();
        setTitle("All Bookings - View & Manage");
        setSize(1200, 580);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        initUI();
        loadBookings("All");
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(PRIMARY); header.setPreferredSize(new Dimension(0, 55));
        header.setBorder(new EmptyBorder(0, 20, 0, 20));
        JLabel title = new JLabel("📋  All Bookings - View & Manage");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16)); title.setForeground(WHITE);
        header.add(title, BorderLayout.WEST);

        // Toolbar
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        toolbar.setBackground(WHITE);
        toolbar.setBorder(new MatteBorder(0, 0, 1, 0, Theme.BORDER_CLR));

        cmbFilter = new JComboBox<>(new String[]{"All","Confirmed","Completed","Cancelled","Pending"});
        cmbFilter.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        JButton btnFilter   = btn("🔍 Filter",              new Color(59, 130, 246));
        JButton btnComplete = btn("✅ Complete / Return",    new Color(5, 150, 105));
        JButton btnCancel   = btn("❌ Cancel Booking",       new Color(220, 38, 38));
        JButton btnBill     = btn("🧾 View Bill",            PRIMARY);
        JButton btnRefresh  = btn("🔄 Refresh",             Theme.TEXT_LIGHT);

        toolbar.add(new JLabel("Status: ")); toolbar.add(cmbFilter);
        toolbar.add(btnFilter); toolbar.add(btnComplete); toolbar.add(btnCancel);
        toolbar.add(btnBill); toolbar.add(btnRefresh);

        // Table
        String[] cols = {"#","ID","Customer","Vehicle","Type","From","To","Days",
                          "Base(₹)","W.End(₹)","Discount(₹)","Total(₹)","Advance(₹)","Fine(₹)","Balance(₹)","Status"};
        tableModel = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        table = new JTable(tableModel);
        styleTable();

        btnFilter.addActionListener(e -> loadBookings((String) cmbFilter.getSelectedItem()));
        btnRefresh.addActionListener(e -> loadBookings((String) cmbFilter.getSelectedItem()));
        btnComplete.addActionListener(e -> completeWithLateFine());
        btnCancel.addActionListener(e -> cancelBooking());
        btnBill.addActionListener(e -> viewBill());

        JPanel center = new JPanel(new BorderLayout());
        center.add(toolbar, BorderLayout.NORTH);
        center.add(new JScrollPane(table), BorderLayout.CENTER);

        // Legend
        JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 4));
        legend.setBackground(new Color(255, 251, 235));
        legend.setBorder(new EmptyBorder(3, 10, 3, 10));
        legend.add(legendDot(new Color(37, 99, 235), "Confirmed"));
        legend.add(legendDot(new Color(5, 150, 105), "Completed"));
        legend.add(legendDot(new Color(220, 38, 38), "Cancelled"));
        legend.add(new JLabel("  |  W.End = Weekend Surcharge  |  Fine = Late Return Fine"));

        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(legend, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private JLabel legendDot(Color c, String label) {
        JLabel l = new JLabel("● " + label);
        l.setForeground(c); l.setFont(new Font("Segoe UI", Font.BOLD, 11)); return l;
    }

    private void loadBookings(String filter) {
        try {
            tableModel.setRowCount(0);
            bookings = "All".equals(filter) ? bookingDAO.getAllBookingsWithDetails()
                                            : bookingDAO.getBookingsByStatus(filter);
            int i = 1;
            for (Booking b : bookings) {
                tableModel.addRow(new Object[]{
                    i++, b.getBookingId(), b.getCustomerName(), b.getVehicleName(),
                    b.getVehicleType(), b.getFromDate(), b.getToDate(), b.getNumDays(),
                    fmt(b.getBaseRent()), fmt(b.getWeekendSurcharge()),
                    fmt(b.getLongRentalDiscount()), fmt(b.getTotalRent()),
                    fmt(b.getAdvancePaid()), fmt(b.getLateFine()),
                    fmt(b.getBalanceDue()), b.getStatus()
                });
            }
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage()); }
    }

    private Booking selected() {
        int row = table.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Please select a booking first.", "No selection", JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        return bookings.get(table.convertRowIndexToModel(row));
    }

    private void completeWithLateFine() {
        Booking b = selected();
        if (b != null && BookingActions.complete(this, b)) loadBookings((String) cmbFilter.getSelectedItem());
    }

    private void cancelBooking() {
        Booking b = selected();
        if (b != null && BookingActions.cancel(this, b)) loadBookings((String) cmbFilter.getSelectedItem());
    }

    private void viewBill() {
        Booking b = selected();
        if (b != null) BookingActions.showBill(this, b);
    }

    private void styleTable() {
        table.setRowHeight(26); table.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 11));
        table.getTableHeader().setBackground(PRIMARY); table.getTableHeader().setForeground(WHITE);
        table.setSelectionBackground(new Color(254, 243, 199)); table.setGridColor(Theme.BORDER_CLR);
        // Color Status column (index 15)
        table.getColumnModel().getColumn(15).setCellRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel, boolean foc, int r, int c) {
                Component comp = super.getTableCellRendererComponent(t, val, sel, foc, r, c);
                String v = val != null ? val.toString() : "";
                switch (v) {
                    case "Confirmed": comp.setForeground(new Color(37,99,235)); break;
                    case "Completed": comp.setForeground(new Color(5,150,105)); break;
                    case "Cancelled": comp.setForeground(new Color(220,38,38)); break;
                    default: comp.setForeground(Color.GRAY);
                }
                ((JLabel)comp).setFont(((JLabel)comp).getFont().deriveFont(Font.BOLD));
                ((JLabel)comp).setHorizontalAlignment(SwingConstants.CENTER);
                return comp;
            }
        });
        // Color Fine column (index 13) in orange if > 0
        table.getColumnModel().getColumn(13).setCellRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel, boolean foc, int r, int c) {
                Component comp = super.getTableCellRendererComponent(t, val, sel, foc, r, c);
                try {
                    double fine = Double.parseDouble(val.toString());
                    comp.setForeground(fine > 0 ? new Color(220, 38, 38) : Color.GRAY);
                    if (fine > 0) ((JLabel)comp).setFont(((JLabel)comp).getFont().deriveFont(Font.BOLD));
                } catch (Exception ignored) {}
                ((JLabel)comp).setHorizontalAlignment(SwingConstants.RIGHT);
                return comp;
            }
        });
    }

    private String fmt(double v) { return String.format("%.2f", v); }
    private JButton btn(String t, Color bg) {
        JButton b = new JButton(t); b.setFont(new Font("Segoe UI", Font.BOLD, 11));
        b.setBackground(bg); b.setForeground(WHITE); b.setFocusPainted(false); b.setBorderPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setBorder(new EmptyBorder(6,10,6,10)); return b;
    }
}
