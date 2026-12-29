package com.vrms.gui;

import com.vrms.dao.CustomerDAO;
import com.vrms.model.Customer;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.util.List;

/** Staff can view and verify customer details - no add/edit/delete. */
public class StaffCustomerView extends JFrame {

    private JTable table;
    private DefaultTableModel tableModel;
    private CustomerDAO customerDAO;
    private List<Customer> customers;
    private JTextField txtSearch;

    private static final Color PRIMARY = new Color(124, 58, 237);
    private static final Color WHITE   = Color.WHITE;
    private static final Color BG      = Theme.PAGE_BG;

    public StaffCustomerView() {
        customerDAO = new CustomerDAO();
        setTitle("Customer Details - Staff View");
        setSize(1000, 560);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        initUI();
        loadCustomers();
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(PRIMARY); header.setPreferredSize(new Dimension(0, 55));
        header.setBorder(new EmptyBorder(0, 20, 0, 20));
        JLabel title = new JLabel("👥  Customer Details (View Only)");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16)); title.setForeground(WHITE);
        header.add(title, BorderLayout.WEST);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        toolbar.setBackground(WHITE); toolbar.setBorder(new MatteBorder(0, 0, 1, 0, Theme.BORDER_CLR));

        txtSearch = new JTextField(18); txtSearch.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        txtSearch.setBorder(new CompoundBorder(BorderFactory.createLineBorder(new Color(203,213,225)), new EmptyBorder(4,8,4,8)));
        JButton btnSearch  = btn("🔍 Search", PRIMARY);
        JButton btnRefresh = btn("🔄 Refresh", new Color(37, 99, 235));
        JButton btnVerify  = btn("✔ Verify Customer", new Color(5, 150, 105));

        toolbar.add(new JLabel("Search: ")); toolbar.add(txtSearch);
        toolbar.add(btnSearch); toolbar.add(btnRefresh); toolbar.add(btnVerify);

        String[] cols = {"#","Customer ID","Full Name","Email","Phone","License No","ID Proof","Registered"};
        tableModel = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        table = new JTable(tableModel);
        styleTable(table);

        btnSearch.addActionListener(e -> searchCustomers());
        btnRefresh.addActionListener(e -> { txtSearch.setText(""); loadCustomers(); });
        btnVerify.addActionListener(e -> verifyCustomer());
        txtSearch.addKeyListener(new KeyAdapter() {
            public void keyPressed(KeyEvent e) { if (e.getKeyCode() == KeyEvent.VK_ENTER) searchCustomers(); }
        });

        JPanel center = new JPanel(new BorderLayout());
        center.add(toolbar, BorderLayout.NORTH);
        center.add(new JScrollPane(table), BorderLayout.CENTER);

        JLabel info = new JLabel("  ℹ Staff can view and verify customer details. Contact Admin to add/edit customers.");
        info.setFont(new Font("Segoe UI", Font.ITALIC, 11)); info.setForeground(Theme.TEXT_LIGHT);
        info.setBorder(new EmptyBorder(5, 10, 5, 10));
        info.setBackground(new Color(245, 243, 255)); info.setOpaque(true);

        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(info, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void loadCustomers() {
        try {
            customers = customerDAO.getAllCustomers();
            tableModel.setRowCount(0);
            int i = 1;
            for (Customer c : customers) {
                tableModel.addRow(new Object[]{
                    i++, c.getCustomerId(), c.getFullName(), c.getEmail(),
                    c.getPhone(), c.getLicenseNo(), c.getIdProofType() + ": " + c.getIdProofNo(),
                    c.getRegisteredDate()
                });
            }
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage()); }
    }

    private void searchCustomers() {
        String kw = txtSearch.getText().trim();
        if (kw.isEmpty()) { loadCustomers(); return; }
        try {
            customers = customerDAO.searchCustomers(kw);
            tableModel.setRowCount(0);
            int i = 1;
            for (Customer c : customers) {
                tableModel.addRow(new Object[]{
                    i++, c.getCustomerId(), c.getFullName(), c.getEmail(),
                    c.getPhone(), c.getLicenseNo(), c.getIdProofType() + ": " + c.getIdProofNo(),
                    c.getRegisteredDate()
                });
            }
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage()); }
    }

    private void verifyCustomer() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, "Select a customer to verify."); return; }
        Customer c = customers.get(row);
        String info = String.format(
            "═══════════════════════════════\n  CUSTOMER VERIFICATION\n═══════════════════════════════\n" +
            "  ID       : %d\n  Name     : %s\n  Email    : %s\n  Phone    : %s\n" +
            "  License  : %s\n  ID Proof : %s - %s\n  Address  : %s\n  Reg. Date: %s\n═══════════════════════════════\n\n  ✅ Customer details verified.",
            c.getCustomerId(), c.getFullName(), c.getEmail(), c.getPhone(),
            c.getLicenseNo(), c.getIdProofType(), c.getIdProofNo(), c.getAddress(), c.getRegisteredDate()
        );
        JTextArea area = new JTextArea(info);
        area.setFont(new Font("Courier New", Font.PLAIN, 12)); area.setEditable(false);
        JOptionPane.showMessageDialog(this, area, "Customer Verification", JOptionPane.INFORMATION_MESSAGE);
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
        t.setSelectionBackground(new Color(237, 233, 254)); t.setGridColor(Theme.BORDER_CLR);
    }
}
