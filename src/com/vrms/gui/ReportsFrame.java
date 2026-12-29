package com.vrms.gui;

import com.vrms.dao.BookingDAO;
import com.vrms.dao.CustomerDAO;
import com.vrms.dao.VehicleDAO;
import com.vrms.dao.MaintenanceDAO;
import com.vrms.util.SessionManager;
import com.vrms.util.VRMSException;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public class ReportsFrame extends JFrame {

    private BookingDAO  bookingDAO;
    private VehicleDAO  vehicleDAO;
    private CustomerDAO customerDAO;
    private MaintenanceDAO maintenanceDAO;

    public ReportsFrame() {
        // ── ROLE GUARD ───────────────────────────────────────
        try {
            SessionManager.requireRole("ADMIN", "STAFF");
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(null, ex.getMessage(), "Access Denied", JOptionPane.ERROR_MESSAGE);
            dispose(); return;
        }

        bookingDAO     = new BookingDAO();
        vehicleDAO     = new VehicleDAO();
        customerDAO    = new CustomerDAO();
        maintenanceDAO = new MaintenanceDAO();

        setTitle("Reports & Analytics");
        setSize(1050, 650);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        buildUI();
    }

    private void buildUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.PAGE_BG);
        root.add(Theme.pageHeader("📊","Reports & Analytics","Revenue, bookings, vehicles and maintenance insights", Theme.PURPLE), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(Theme.F_SUBHEAD);
        tabs.setBorder(new EmptyBorder(10, 14, 14, 14));
        tabs.setBackground(Theme.PAGE_BG);

        tabs.addTab("📈 Revenue Summary",   buildRevenueTab());
        tabs.addTab("🚗 Vehicle Report",     buildVehicleTab());
        tabs.addTab("📋 Booking Report",     buildBookingTab());
        tabs.addTab("🔧 Maintenance Cost",   buildMaintenanceTab());

        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);
    }

    // ── TAB 1: Revenue Summary ───────────────────────────────
    private JPanel buildRevenueTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 14));
        panel.setBackground(Theme.PAGE_BG);
        panel.setBorder(new EmptyBorder(14, 0, 0, 0));

        // Top summary cards
        JPanel cards = new JPanel(new GridLayout(1, 4, 12, 0));
        cards.setBackground(Theme.PAGE_BG);
        try {
            double totalRev   = bookingDAO.getTotalRevenue();
            int    totalBooks = bookingDAO.getTotalBookings();
            int    active     = bookingDAO.getActiveBookings();
            int    customers  = customerDAO.getAllCustomers().size();
            cards.add(Theme.statCard("Total Revenue",    "₹"+String.format("%,.0f",totalRev), "Rent + fines, confirmed & completed", Theme.GREEN));
            cards.add(Theme.statCard("Total Bookings",   String.valueOf(totalBooks),           "All statuses incl. cancelled",     Theme.BLUE));
            cards.add(Theme.statCard("Active Bookings",  String.valueOf(active),               "Currently confirmed",     Theme.ORANGE));
            cards.add(Theme.statCard("Total Customers",  String.valueOf(customers),            "Registered customers",    Theme.PURPLE));
        } catch (SQLException ex) { cards.add(new JLabel("Error: " + ex.getMessage())); }

        // Revenue by vehicle type table
        JPanel tablePanel = new JPanel(new BorderLayout());
        tablePanel.setBackground(Theme.CARD_BG);
        tablePanel.setBorder(BorderFactory.createLineBorder(Theme.BORDER_CLR));

        JLabel tLabel = Theme.heading("  Revenue by Vehicle Type", Theme.PURPLE);
        tLabel.setBorder(new EmptyBorder(10, 14, 10, 0));
        tLabel.setOpaque(true); tLabel.setBackground(Theme.CARD_BG);

        String[] cols = {"Vehicle Type","Total Bookings","Total Revenue (₹)","Total Fines (₹)","Grand Total (₹)"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c){return false;} };
        JTable table = new JTable(model);
        Theme.styleTable(table, Theme.PURPLE);

        JPanel btnBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        btnBar.setBackground(Theme.CARD_BG);
        JTextField txtFrom = Theme.field(""); txtFrom.setText(LocalDate.now().withDayOfMonth(1).toString()); txtFrom.setPreferredSize(new Dimension(130,32));
        JTextField txtTo   = Theme.field(""); txtTo.setText(LocalDate.now().toString()); txtTo.setPreferredSize(new Dimension(130,32));
        JButton btnLoad = Theme.btn("📊 Generate Report", Theme.PURPLE);
        btnBar.add(new JLabel("From:")); btnBar.add(txtFrom);
        btnBar.add(new JLabel("To:"));   btnBar.add(txtTo);
        btnBar.add(btnLoad);

        btnLoad.addActionListener(e -> {
            try {
                model.setRowCount(0);
                java.util.List<BookingDAO.RevenueRow> rows = bookingDAO.getRevenueReport(txtFrom.getText(), txtTo.getText());
                if (rows.isEmpty()) {
                    model.addRow(new Object[]{"No bookings with pick-up dates in this period.", "", "", "", ""});
                    return;
                }
                double grandTotal = 0; int totalBookings = 0;
                for (BookingDAO.RevenueRow r : rows) {
                    double rentOnly = r.revenue - r.fines;
                    grandTotal += r.revenue; totalBookings += r.bookings;
                    model.addRow(new Object[]{
                        r.vehicleType, r.bookings,
                        String.format("₹%,.2f", rentOnly),
                        String.format("₹%,.2f", r.fines),
                        String.format("₹%,.2f", r.revenue)
                    });
                }
                model.addRow(new Object[]{"─── TOTAL ───", totalBookings, "", "", String.format("₹%,.2f", grandTotal)});
            } catch (VRMSException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Check the dates", JOptionPane.WARNING_MESSAGE);
            } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE); }
        });

        JPanel tableTop = new JPanel(new BorderLayout());
        tableTop.setBackground(Theme.CARD_BG);
        tableTop.add(tLabel, BorderLayout.NORTH);
        tableTop.add(btnBar, BorderLayout.CENTER);
        tablePanel.add(tableTop, BorderLayout.NORTH);
        tablePanel.add(Theme.scroll(table), BorderLayout.CENTER);

        panel.add(cards, BorderLayout.NORTH);
        panel.add(tablePanel, BorderLayout.CENTER);
        return panel;
    }

    // ── TAB 2: Vehicle Report ────────────────────────────────
    private JPanel buildVehicleTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(Theme.PAGE_BG);
        panel.setBorder(new EmptyBorder(14, 0, 0, 0));

        String[] cols = {"Vehicle ID","Name","Type","Status","Rent/Day (₹)","Times Rented","Revenue Generated"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r,int c){return false;} };
        JTable table = new JTable(model);
        Theme.styleTable(table, Theme.BLUE);

        // Status column coloring
        table.getColumnModel().getColumn(3).setCellRenderer(new DefaultTableCellRenderer(){
            public Component getTableCellRendererComponent(JTable t,Object val,boolean sel,boolean foc,int r,int c){
                JLabel l=(JLabel)super.getTableCellRendererComponent(t,val,sel,foc,r,c);
                String v=val!=null?val.toString():"";
                if("Available".equals(v))   l.setForeground(Theme.GREEN);
                else if("Rented".equals(v)) l.setForeground(Theme.BLUE);
                else                        l.setForeground(Theme.ORANGE);
                l.setFont(l.getFont().deriveFont(Font.BOLD));
                l.setHorizontalAlignment(SwingConstants.CENTER);
                return l;
            }
        });

        JPanel toolbar = Theme.toolbar();
        JButton btnLoad = Theme.btn("🔄 Load Vehicle Report", Theme.BLUE);
        toolbar.add(btnLoad);

        // Most rented panel
        JPanel mostRented = new JPanel(new BorderLayout());
        mostRented.setBackground(Theme.CARD_BG);
        mostRented.setBorder(new CompoundBorder(BorderFactory.createLineBorder(Theme.BORDER_CLR), new EmptyBorder(10,14,10,14)));
        mostRented.setPreferredSize(new Dimension(0, 80));
        JLabel mrLabel = new JLabel("🏆  Most Rented Vehicle: press 'Load Vehicle Report'");
        mrLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
        mrLabel.setForeground(Theme.ORANGE);
        mostRented.add(mrLabel, BorderLayout.CENTER);

        btnLoad.addActionListener(e -> {
            try {
                model.setRowCount(0);
                // One query for all vehicles (instead of re-reading every booking once per vehicle).
                java.util.Map<String, BookingDAO.VehicleUsage> usage = new java.util.HashMap<>();
                for (BookingDAO.VehicleUsage u : bookingDAO.getVehicleUsage()) usage.put(u.vehicleId, u);
                String best = "N/A"; int bestCount = 0;
                for (var v : vehicleDAO.getAllVehicles()) {
                    BookingDAO.VehicleUsage u = usage.get(v.getVehicleId());
                    int count = u == null ? 0 : u.bookings;
                    double rev = u == null ? 0 : u.revenue;
                    model.addRow(new Object[]{
                        v.getVehicleId(), v.getVehicleName(), v.getVehicleType(),
                        v.getAvailability(), String.format("₹%,.2f", v.getRentPerDay()), count, String.format("₹%,.2f", rev)
                    });
                    if (count > bestCount) { bestCount = count; best = v.getVehicleName() + " (" + count + " rentals)"; }
                }
                mrLabel.setText("🏆  Most Rented Vehicle: " + best);
            } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE); }
        });

        panel.add(mostRented, BorderLayout.NORTH);
        JPanel center = new JPanel(new BorderLayout());
        center.setBackground(Theme.PAGE_BG);
        center.add(toolbar, BorderLayout.NORTH);
        center.add(Theme.scroll(table), BorderLayout.CENTER);
        panel.add(center, BorderLayout.CENTER);
        return panel;
    }

    // ── TAB 3: Booking Report ────────────────────────────────
    private JPanel buildBookingTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(Theme.PAGE_BG);
        panel.setBorder(new EmptyBorder(14, 0, 0, 0));

        // Status summary cards
        JPanel statusCards = new JPanel(new GridLayout(1, 4, 12, 0));
        statusCards.setBackground(Theme.PAGE_BG);

        String[] cols = {"#","Booking ID","Customer","Vehicle","From","To","Days","Total(₹)","Fine(₹)","Status"};
        DefaultTableModel model = new DefaultTableModel(cols, 0){public boolean isCellEditable(int r,int c){return false;}};
        JTable table = new JTable(model);
        Theme.styleTable(table, Theme.ORANGE);

        // Status column coloring
        table.getColumnModel().getColumn(9).setCellRenderer(new DefaultTableCellRenderer(){
            public Component getTableCellRendererComponent(JTable t,Object val,boolean sel,boolean foc,int r,int c){
                JLabel l=(JLabel)super.getTableCellRendererComponent(t,val,sel,foc,r,c);
                String v=val!=null?val.toString():"";
                switch(v){
                    case "Confirmed":  l.setForeground(Theme.BLUE);   break;
                    case "Completed":  l.setForeground(Theme.GREEN);  break;
                    case "Cancelled":  l.setForeground(Theme.RED);    break;
                    default:           l.setForeground(Theme.TEXT_MID);
                }
                l.setFont(l.getFont().deriveFont(Font.BOLD));
                l.setHorizontalAlignment(SwingConstants.CENTER);
                return l;
            }
        });

        JPanel toolbar = Theme.toolbar();
        JComboBox<String> cmbStatus = Theme.combo(new String[]{"All","Confirmed","Completed","Cancelled","Pending"});
        cmbStatus.setPreferredSize(new Dimension(150, 32));
        JButton btnLoad = Theme.btn("🔄 Load Bookings", Theme.ORANGE);
        toolbar.add(new JLabel("Filter: ")); toolbar.add(cmbStatus); toolbar.add(btnLoad);

        btnLoad.addActionListener(e -> {
            try {
                model.setRowCount(0); statusCards.removeAll();
                String filter = (String)cmbStatus.getSelectedItem();
                var list = "All".equals(filter) ? bookingDAO.getAllBookingsWithDetails()
                                                 : bookingDAO.getBookingsByStatus(filter);
                long conf = list.stream().filter(b->"Confirmed".equals(b.getStatus())).count();
                long comp = list.stream().filter(b->"Completed".equals(b.getStatus())).count();
                long canc = list.stream().filter(b->"Cancelled".equals(b.getStatus())).count();
                long pend = list.stream().filter(b->"Pending".equals(b.getStatus())).count();
                statusCards.add(Theme.statCard("Confirmed", String.valueOf(conf), "Active rentals",   Theme.BLUE));
                statusCards.add(Theme.statCard("Completed", String.valueOf(comp), "Returned",         Theme.GREEN));
                statusCards.add(Theme.statCard("Cancelled", String.valueOf(canc), "Refund processed", Theme.RED));
                statusCards.add(Theme.statCard("Pending",   String.valueOf(pend), "Awaiting confirm", Theme.ORANGE));
                statusCards.revalidate(); statusCards.repaint();
                int i=1;
                for (var b : list)
                    model.addRow(new Object[]{i++, b.getBookingId(), b.getCustomerName(), b.getVehicleName(),
                        b.getFromDate(), b.getToDate(), b.getNumDays(),
                        String.format("%.2f",b.getTotalRent()), String.format("%.2f",b.getLateFine()), b.getStatus()});
            } catch (SQLException ex) { JOptionPane.showMessageDialog(this,"Error: "+ex.getMessage()); }
        });

        panel.add(statusCards, BorderLayout.NORTH);
        JPanel center = new JPanel(new BorderLayout());
        center.setBackground(Theme.PAGE_BG);
        center.add(toolbar, BorderLayout.NORTH);
        center.add(Theme.scroll(table), BorderLayout.CENTER);
        panel.add(center, BorderLayout.CENTER);
        return panel;
    }

    // ── TAB 4: Maintenance Cost ──────────────────────────────
    private JPanel buildMaintenanceTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(Theme.PAGE_BG);
        panel.setBorder(new EmptyBorder(14, 0, 0, 0));

        String[] cols = {"Log ID","Vehicle","Type","Cost (₹)","Start Date","End Date","Status","Technician"};
        DefaultTableModel model = new DefaultTableModel(cols,0){public boolean isCellEditable(int r,int c){return false;}};
        JTable table = new JTable(model);
        Theme.styleTable(table, Theme.RED);

        JPanel toolbar = Theme.toolbar();
        JButton btnLoad = Theme.btn("🔄 Load Maintenance", Theme.RED);
        JLabel lblTotal = new JLabel("  Total Cost: —");
        lblTotal.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblTotal.setForeground(Theme.RED);
        toolbar.add(btnLoad); toolbar.add(Box.createHorizontalStrut(20)); toolbar.add(lblTotal);

        btnLoad.addActionListener(e -> {
            try {
                model.setRowCount(0);
                var logs = maintenanceDAO.getAllLogs();
                double total = 0;
                for (var log : logs) {
                    total += log.getCost();
                    model.addRow(new Object[]{log.getLogId(), log.getVehicleId()+" - "+log.getVehicleName(),
                        log.getMaintenanceType(), String.format("₹%.2f",log.getCost()),
                        log.getStartDate(), log.getEndDate()!=null?log.getEndDate():"—",
                        log.getStatus(), log.getTechnician()!=null?log.getTechnician():"—"});
                }
                lblTotal.setText("  Total Maintenance Cost: ₹" + String.format("%,.2f", total));
            } catch (SQLException ex) { JOptionPane.showMessageDialog(this,"Error: "+ex.getMessage()); }
        });

        panel.add(toolbar, BorderLayout.NORTH);
        panel.add(Theme.scroll(table), BorderLayout.CENTER);
        return panel;
    }
}
