package com.vrms.gui;

import com.vrms.dao.MaintenanceDAO;
import com.vrms.dao.VehicleDAO;
import com.vrms.model.MaintenanceLog;
import com.vrms.model.Vehicle;
import com.vrms.util.SessionManager;
import com.vrms.util.VRMSException;
import com.vrms.util.Validator;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public class MaintenanceFrame extends JFrame {

    private JTable table;
    private DefaultTableModel tableModel;
    private MaintenanceDAO maintenanceDAO;
    private VehicleDAO     vehicleDAO;
    private List<MaintenanceLog> logs;
    private JComboBox<String> cmbStatusFilter;

    private static final Color PRIMARY = new Color(234, 88, 12);
    private static final Color WHITE   = Color.WHITE;
    private static final Color BG      = Theme.PAGE_BG;

    public MaintenanceFrame() {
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

        maintenanceDAO = new MaintenanceDAO();
        vehicleDAO     = new VehicleDAO();
        setTitle("🔧 Vehicle Maintenance Module");
        setSize(1150, 600);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        initUI();
        loadLogs("All");
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(PRIMARY); header.setPreferredSize(new Dimension(0, 55));
        header.setBorder(new EmptyBorder(0, 20, 0, 20));
        JLabel title = new JLabel("🔧  Vehicle Maintenance Module");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16)); title.setForeground(WHITE);
        JLabel roleInfo = new JLabel(SessionManager.isStaff() ? "STAFF — Full CRUD" : "ADMIN");
        roleInfo.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        roleInfo.setForeground(new Color(255, 200, 150));
        header.add(title, BorderLayout.WEST); header.add(roleInfo, BorderLayout.EAST);

        // Toolbar
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        toolbar.setBackground(WHITE); toolbar.setBorder(new MatteBorder(0,0,1,0,new Color(226,232,240)));

        cmbStatusFilter = new JComboBox<>(new String[]{"All","Scheduled","In Progress","Completed"});
        cmbStatusFilter.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        JButton btnFilter   = btn("🔍 Filter",             new Color(59,130,246));
        JButton btnAdd      = btn("➕ Log Maintenance",     PRIMARY);
        JButton btnStart    = btn("🔧 Mark In Progress",    new Color(245,158,11));
        JButton btnComplete = btn("✅ Mark Completed",      new Color(5,150,105));
        JButton btnDelete   = btn("🗑 Delete",              new Color(220,38,38));
        JButton btnRefresh  = btn("🔄 Refresh",            new Color(107,114,128));
        JButton btnVehicles = btn("🚗 Vehicle Status",      new Color(30,58,138));

        toolbar.add(new JLabel("Filter: ")); toolbar.add(cmbStatusFilter);
        toolbar.add(btnFilter); toolbar.add(btnAdd); toolbar.add(btnStart);
        toolbar.add(btnComplete); toolbar.add(btnDelete); toolbar.add(btnRefresh); toolbar.add(btnVehicles);

        // Table
        String[] cols = {"ID","Vehicle ID","Vehicle Name","Type","Description","Cost (₹)","Start Date","End Date","Technician","Status","Logged By","Expected End"};
        tableModel = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        table = new JTable(tableModel);
        styleTable();

        btnFilter.addActionListener(e -> loadLogs((String) cmbStatusFilter.getSelectedItem()));
        btnRefresh.addActionListener(e -> loadLogs((String) cmbStatusFilter.getSelectedItem()));
        btnAdd.addActionListener(e -> addLog());
        btnStart.addActionListener(e -> markInProgress());
        btnComplete.addActionListener(e -> markCompleted());
        btnDelete.addActionListener(e -> deleteLog());
        btnVehicles.addActionListener(e -> showVehicleStatus());

        JPanel center = new JPanel(new BorderLayout());
        center.add(toolbar, BorderLayout.NORTH);
        center.add(new JScrollPane(table), BorderLayout.CENTER);

        // Info bar
        JLabel info = new JLabel(
            "  ℹ Flow: Scheduled → In Progress → Completed. A job blocks bookings for its period (until its expected end, or until completed). Jobs cannot overlap existing bookings.");
        info.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        info.setForeground(new Color(107,114,128));
        info.setBorder(new EmptyBorder(4,10,4,10));
        info.setBackground(new Color(255,247,237)); info.setOpaque(true);

        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(info, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void loadLogs(String filter) {
        try {
            tableModel.setRowCount(0);
            logs = "All".equals(filter) ? maintenanceDAO.getAllLogs()
                                        : maintenanceDAO.getLogsByStatus(filter);
            for (MaintenanceLog log : logs) {
                tableModel.addRow(new Object[]{
                    log.getLogId(), log.getVehicleId(), log.getVehicleName(),
                    log.getMaintenanceType(), log.getDescription(),
                    String.format("%.2f", log.getCost()),
                    log.getStartDate(), log.getEndDate() != null ? log.getEndDate() : "—",
                    log.getTechnician() != null ? log.getTechnician() : "—",
                    log.getStatus(), log.getLoggedBy(),
                    log.getExpectedEndDate() != null ? log.getExpectedEndDate() : "—"
                });
            }
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage()); }
    }

    private void addLog() {
        try {
            List<Vehicle> vehicles = vehicleDAO.getAllVehicles();
            String[] vIds = vehicles.stream()
                .map(v -> v.getVehicleId() + " - " + v.getVehicleName() + " [" + v.getAvailability() + "]")
                .toArray(String[]::new);

            JComboBox<String> cmbVehicle = new JComboBox<>(vIds);
            cmbVehicle.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            JComboBox<String> cmbType = new JComboBox<>(new String[]{
                "Oil Change","Tire Replacement","Brake Service","Engine Repair",
                "AC Service","Battery Replacement","Body Repair","Full Service","Other"});
            cmbType.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            JTextArea txtDesc   = new JTextArea(3, 20); txtDesc.setFont(new Font("Segoe UI",Font.PLAIN,12));
            JTextField txtCost  = new JTextField("0", 10);
            JTextField txtStart = new JTextField(LocalDate.now().toString(), 12);
            JTextField txtTech  = new JTextField(15);
            JTextField txtExpectedEnd = new JTextField(12);
            txtExpectedEnd.setToolTipText("Optional. Without it the vehicle stays blocked for bookings until the job is completed.");
            JCheckBox chkMarkMaint = new JCheckBox("Start now (vehicle goes to 'Under Maintenance'; untick to only schedule it)", true);
            chkMarkMaint.setFont(new Font("Segoe UI", Font.BOLD, 12));
            chkMarkMaint.setForeground(new Color(220, 38, 38));

            JPanel form = new JPanel(new GridBagLayout());
            form.setBorder(new EmptyBorder(8,8,8,8));
            GridBagConstraints g = new GridBagConstraints();
            g.fill = GridBagConstraints.HORIZONTAL; g.insets = new Insets(5,5,5,5);
            int r = 0;
            addRow(form,g,r++,"Select Vehicle *:", cmbVehicle);
            addRow(form,g,r++,"Maintenance Type *:", cmbType);
            addRow(form,g,r++,"Description:", new JScrollPane(txtDesc));
            addRow(form,g,r++,"Cost (₹):", txtCost);
            addRow(form,g,r++,"Start Date *:", txtStart);
            addRow(form,g,r++,"Expected End (optional):", txtExpectedEnd);
            addRow(form,g,r++,"Technician:", txtTech);
            g.gridx=0; g.gridy=r; g.gridwidth=2; form.add(chkMarkMaint, g);

            int res = JOptionPane.showConfirmDialog(this, new JScrollPane(form),
                "Log New Maintenance", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (res != JOptionPane.OK_OPTION) return;

            int vIdx = cmbVehicle.getSelectedIndex();
            Vehicle vehicle = vehicles.get(vIdx);

            double cost = Validator.parseAmount(txtCost.getText().trim().isEmpty() ? "0" : txtCost.getText().trim(), "Cost");

            MaintenanceLog log = new MaintenanceLog();
            log.setVehicleId(vehicle.getVehicleId());
            log.setMaintenanceType((String) cmbType.getSelectedItem());
            log.setDescription(txtDesc.getText().trim());
            log.setCost(cost);
            log.setStartDate(txtStart.getText().trim());
            log.setExpectedEndDate(txtExpectedEnd.getText().trim());
            log.setTechnician(txtTech.getText().trim());

            maintenanceDAO.addLog(log, chkMarkMaint.isSelected());   // one transaction: job + vehicle status

            // Mark vehicle under maintenance if checkbox checked
            if (chkMarkMaint.isSelected()) {
                JOptionPane.showMessageDialog(this,
                    "✅ Maintenance logged!\n🔧 Vehicle '" + vehicle.getVehicleName() +
                    "' is now 'Under Maintenance'.\n⚠ It cannot be booked for the maintenance period.",
                    "Logged", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this, "✅ Maintenance scheduled.\nThe vehicle cannot be booked for the maintenance period.");
            }
            loadLogs((String) cmbStatusFilter.getSelectedItem());
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot complete this action", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE); }
    }

    private void markInProgress() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, "Select a log entry."); return; }
        MaintenanceLog log = logs.get(table.convertRowIndexToModel(row));
        if ("Completed".equals(log.getStatus())) {
            JOptionPane.showMessageDialog(this, "This maintenance is already completed."); return;
        }
        try {
            maintenanceDAO.startLog(log.getLogId());     // job + vehicle status in one transaction
            JOptionPane.showMessageDialog(this,
                "🔧 Maintenance is now 'In Progress'.\nThe vehicle is set to 'Under Maintenance'.",
                "Updated", JOptionPane.INFORMATION_MESSAGE);
            loadLogs((String) cmbStatusFilter.getSelectedItem());
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot complete this action", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE); }
    }

    private void markCompleted() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, "Select a log entry."); return; }
        MaintenanceLog log = logs.get(table.convertRowIndexToModel(row));
        if ("Completed".equals(log.getStatus())) {
            JOptionPane.showMessageDialog(this, "Already completed."); return;
        }
        JTextField txtEndDate = new JTextField(LocalDate.now().toString(), 12);
        int res = JOptionPane.showConfirmDialog(this,
            new Object[]{"Completion Date:", txtEndDate},
            "Mark Completed", JOptionPane.OK_CANCEL_OPTION);
        if (res != JOptionPane.OK_OPTION) return;
        try {
            java.util.List<Integer> overrun = maintenanceDAO.completeLog(log.getLogId(), txtEndDate.getText().trim());
            JOptionPane.showMessageDialog(this,
                "✅ Maintenance completed!\n🚗 The vehicle is available again (unless another job is still in progress).",
                "Completed", JOptionPane.INFORMATION_MESSAGE);
            if (!overrun.isEmpty())
                JOptionPane.showMessageDialog(this,
                    "The job ran past its planned period and overlaps these bookings: " + overrun +
                    "\nPlease contact those customers or reschedule/cancel the bookings.",
                    "Booking conflict", JOptionPane.WARNING_MESSAGE);
            loadLogs((String) cmbStatusFilter.getSelectedItem());
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot complete this action", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE); }
    }

    private void deleteLog() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, "Select a log entry."); return; }
        MaintenanceLog log = logs.get(table.convertRowIndexToModel(row));
        int confirm = JOptionPane.showConfirmDialog(this,
            "Delete maintenance log #" + log.getLogId() + " (" + log.getMaintenanceType() + ")?\nThis cannot be undone.", "Confirm Delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm == JOptionPane.YES_OPTION) {
            try {
                maintenanceDAO.deleteLog(log.getLogId());
                JOptionPane.showMessageDialog(this, "Deleted successfully.");
                loadLogs((String) cmbStatusFilter.getSelectedItem());
            } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot complete this action", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE); }
        }
    }

    private void showVehicleStatus() {
        try {
            List<Vehicle> vehicles = vehicleDAO.getAllVehicles();
            String[] cols = {"Vehicle ID","Name","Type","Rent/Day","Status"};
            Object[][] data = new Object[vehicles.size()][5];
            for (int i = 0; i < vehicles.size(); i++) {
                Vehicle v = vehicles.get(i);
                data[i] = new Object[]{v.getVehicleId(), v.getVehicleName(), v.getVehicleType(),
                    "₹"+v.getRentPerDay(), v.getAvailability()};
            }
            JTable vTable = new JTable(data, cols);
            vTable.setRowHeight(26); vTable.setFont(new Font("Segoe UI",Font.PLAIN,12));
            vTable.getTableHeader().setFont(new Font("Segoe UI",Font.BOLD,12));
            vTable.getTableHeader().setBackground(PRIMARY); vTable.getTableHeader().setForeground(WHITE);
            // Color status
            vTable.getColumnModel().getColumn(4).setCellRenderer(new DefaultTableCellRenderer(){
                public Component getTableCellRendererComponent(JTable t,Object val,boolean sel,boolean foc,int r,int c){
                    Component comp=super.getTableCellRendererComponent(t,val,sel,foc,r,c);
                    String v=val!=null?val.toString():"";
                    switch(v){
                        case "Available":    comp.setForeground(new Color(5,150,105)); break;
                        case "Rented":       comp.setForeground(new Color(37,99,235)); break;
                        case "Maintenance":  comp.setForeground(new Color(220,38,38)); break;
                    }
                    ((JLabel)comp).setFont(((JLabel)comp).getFont().deriveFont(Font.BOLD));
                    return comp;
                }
            });
            JScrollPane sp = new JScrollPane(vTable);
            sp.setPreferredSize(new Dimension(600, 300));
            JOptionPane.showMessageDialog(this, sp, "Vehicle Status Overview", JOptionPane.PLAIN_MESSAGE);
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage()); }
    }

    private void addRow(JPanel p, GridBagConstraints g, int row, String label, JComponent comp) {
        g.gridx=0; g.gridy=row; g.weightx=0.3; p.add(new JLabel(label), g);
        g.gridx=1; g.weightx=0.7; p.add(comp, g);
    }

    private void styleTable() {
        table.setRowHeight(26); table.setFont(new Font("Segoe UI",Font.PLAIN,11));
        table.getTableHeader().setFont(new Font("Segoe UI",Font.BOLD,11));
        table.getTableHeader().setBackground(PRIMARY); table.getTableHeader().setForeground(WHITE);
        table.setSelectionBackground(new Color(255,237,213)); table.setGridColor(new Color(226,232,240));
        // Status column
        table.getColumnModel().getColumn(9).setCellRenderer(new DefaultTableCellRenderer(){
            public Component getTableCellRendererComponent(JTable t,Object val,boolean sel,boolean foc,int r,int c){
                Component comp=super.getTableCellRendererComponent(t,val,sel,foc,r,c);
                String v=val!=null?val.toString():"";
                switch(v){
                    case "Scheduled":   comp.setForeground(new Color(245,158,11)); break;
                    case "In Progress": comp.setForeground(new Color(220,38,38));  break;
                    case "Completed":   comp.setForeground(new Color(5,150,105));  break;
                }
                ((JLabel)comp).setFont(((JLabel)comp).getFont().deriveFont(Font.BOLD));
                ((JLabel)comp).setHorizontalAlignment(SwingConstants.CENTER);
                return comp;
            }
        });
    }

    private JButton btn(String t, Color bg) {
        JButton b = new JButton(t); b.setFont(new Font("Segoe UI",Font.BOLD,11));
        b.setBackground(bg); b.setForeground(WHITE); b.setFocusPainted(false); b.setBorderPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setBorder(new EmptyBorder(6,10,6,10)); return b;
    }
}
