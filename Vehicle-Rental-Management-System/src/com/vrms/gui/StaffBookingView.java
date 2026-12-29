package com.vrms.gui;

import com.vrms.dao.BookingDAO;
import com.vrms.dao.CustomerDAO;
import com.vrms.dao.VehicleDAO;
import com.vrms.model.Booking;
import com.vrms.model.Customer;
import com.vrms.model.Vehicle;
import com.vrms.util.BillGenerator;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.util.List;

/**
 * Staff booking view — can update status (Complete) and view bills.
 * Staff CANNOT create/cancel bookings (customers do that themselves).
 */
public class StaffBookingView extends JFrame {

    private JTable table;
    private DefaultTableModel tableModel;
    private BookingDAO  bookingDAO;
    private CustomerDAO customerDAO;
    private VehicleDAO  vehicleDAO;
    private List<Booking> bookings;
    private JComboBox<String> cmbFilter;

    private static final Color PRIMARY = new Color(217, 119, 6);
    private static final Color WHITE   = Color.WHITE;

    public StaffBookingView() {
        bookingDAO  = new BookingDAO();
        customerDAO = new CustomerDAO();
        vehicleDAO  = new VehicleDAO();
        setTitle("Bookings Management - Staff");
        setSize(1150, 580);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        initUI();
        loadBookings("All");
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.PAGE_BG);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(PRIMARY); header.setPreferredSize(new Dimension(0, 55));
        header.setBorder(new EmptyBorder(0, 20, 0, 20));
        JLabel title = new JLabel("📋  Bookings Management - Assist & Update Status");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16)); title.setForeground(WHITE);
        header.add(title, BorderLayout.WEST);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        toolbar.setBackground(WHITE); toolbar.setBorder(new MatteBorder(0, 0, 1, 0, Theme.BORDER_CLR));

        cmbFilter = new JComboBox<>(new String[]{"All","Confirmed","Completed","Cancelled","Pending"});
        cmbFilter.setFont(new Font("Segoe UI", Font.PLAIN, 13));

        JButton btnFilter   = btn("🔍 Filter",     new Color(59, 130, 246));
        JButton btnComplete = btn("✅ Mark Complete / Return", new Color(5, 150, 105));
        JButton btnCancel   = btn("❌ Cancel Booking", new Color(220, 38, 38));
        JButton btnBill     = btn("🧾 View Bill",   PRIMARY);
        JButton btnRefresh  = btn("🔄 Refresh",     new Color(37, 99, 235));
        JButton btnPickup   = btn("🚗 Confirm Pickup", new Color(124, 58, 237));

        toolbar.add(new JLabel("Filter: ")); toolbar.add(cmbFilter); toolbar.add(btnFilter);
        toolbar.add(new JSeparator(SwingConstants.VERTICAL));
        toolbar.add(btnPickup); toolbar.add(btnComplete); toolbar.add(btnCancel); toolbar.add(btnBill); toolbar.add(btnRefresh);

        String[] cols = {"#","ID","Customer","Vehicle","Type","From","To","Days","Total(₹)","Advance(₹)","Balance(₹)","Status","Date"};
        tableModel = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        table = new JTable(tableModel);
        styleTable(table);

        btnFilter.addActionListener(e -> loadBookings((String) cmbFilter.getSelectedItem()));
        btnRefresh.addActionListener(e -> loadBookings((String) cmbFilter.getSelectedItem()));
        btnComplete.addActionListener(e -> completeBooking());
        btnBill.addActionListener(e -> viewBill());
        btnCancel.addActionListener(e -> cancelBooking());
        btnPickup.addActionListener(e -> confirmPickup());

        JPanel center = new JPanel(new BorderLayout());
        center.add(toolbar, BorderLayout.NORTH);
        center.add(new JScrollPane(table), BorderLayout.CENTER);

        JLabel info = new JLabel("  ℹ Staff: Use 'Confirm Pickup' when customer collects vehicle. Use 'Mark Complete/Return' when vehicle is returned.");
        info.setFont(new Font("Segoe UI", Font.ITALIC, 11)); info.setForeground(Theme.TEXT_LIGHT);
        info.setBorder(new EmptyBorder(5, 10, 5, 10));
        info.setBackground(new Color(255, 251, 235)); info.setOpaque(true);

        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(info, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void loadBookings(String filter) {
        try {
            tableModel.setRowCount(0);
            if ("All".equals(filter)) bookings = bookingDAO.getAllBookingsWithDetails();
            else bookings = bookingDAO.getBookingsByStatus(filter);
            int i = 1;
            for (Booking b : bookings) {
                tableModel.addRow(new Object[]{
                    i++, b.getBookingId(), b.getCustomerName(), b.getVehicleName(),
                    b.getVehicleType(), b.getFromDate(), b.getToDate(), b.getNumDays(),
                    String.format("%.2f", b.getTotalRent()),
                    String.format("%.2f", b.getAdvancePaid()),
                    String.format("%.2f", b.getBalanceDue()),
                    b.getStatus(), b.getBookingDate()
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

    private void confirmPickup() {
        Booking b = selected();
        if (b != null && BookingActions.pickup(this, b)) loadBookings((String) cmbFilter.getSelectedItem());
    }

    private void completeBooking() {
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
        t.setSelectionBackground(new Color(254, 243, 199)); t.setGridColor(Theme.BORDER_CLR);
        t.getColumnModel().getColumn(11).setCellRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable tbl, Object val, boolean sel, boolean foc, int r, int c) {
                Component comp = super.getTableCellRendererComponent(tbl, val, sel, foc, r, c);
                String v = val != null ? val.toString() : "";
                switch (v) {
                    case "Confirmed": comp.setForeground(new Color(37, 99, 235)); break;
                    case "Completed": comp.setForeground(new Color(5, 150, 105)); break;
                    case "Cancelled": comp.setForeground(new Color(220, 38, 38)); break;
                    default: comp.setForeground(Theme.TEXT_LIGHT);
                }
                ((JLabel) comp).setHorizontalAlignment(SwingConstants.CENTER);
                ((JLabel) comp).setFont(((JLabel) comp).getFont().deriveFont(Font.BOLD));
                return comp;
            }
        });
    }
}
