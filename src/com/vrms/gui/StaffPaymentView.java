package com.vrms.gui;

import com.vrms.dao.PaymentDAO;
import com.vrms.model.Payment;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.util.List;

/** Staff can only view payment records - no add/edit/delete. */
public class StaffPaymentView extends JFrame {

    private JTable table;
    private DefaultTableModel tableModel;
    private PaymentDAO paymentDAO;

    private static final Color PRIMARY = new Color(5, 150, 105);
    private static final Color WHITE   = Color.WHITE;
    private static final Color BG      = Theme.PAGE_BG;

    public StaffPaymentView() {
        paymentDAO = new PaymentDAO();
        setTitle("Payment Records - Staff View");
        setSize(900, 520);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        initUI();
        loadPayments();
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(PRIMARY); header.setPreferredSize(new Dimension(0, 55));
        header.setBorder(new EmptyBorder(0, 20, 0, 20));
        JLabel title = new JLabel("💳  Payment Records (View Only)");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16)); title.setForeground(WHITE);
        header.add(title, BorderLayout.WEST);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        toolbar.setBackground(WHITE); toolbar.setBorder(new MatteBorder(0, 0, 1, 0, Theme.BORDER_CLR));
        JButton btnRefresh = btn("🔄 Refresh", PRIMARY);
        toolbar.add(btnRefresh);
        btnRefresh.addActionListener(e -> loadPayments());

        String[] cols = {"Payment ID","Booking ID","Amount (₹)","Mode","Date","Status","Remarks"};
        tableModel = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c) { return false; } };
        table = new JTable(tableModel);
        table.setRowHeight(28); table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setBackground(PRIMARY); table.getTableHeader().setForeground(WHITE);
        table.setSelectionBackground(new Color(209, 250, 229)); table.setGridColor(Theme.BORDER_CLR);

        JPanel center = new JPanel(new BorderLayout());
        center.add(toolbar, BorderLayout.NORTH);
        center.add(new JScrollPane(table), BorderLayout.CENTER);

        JLabel info = new JLabel("  ℹ Staff can view payment records only. Contact Admin to record payments.");
        info.setFont(new Font("Segoe UI", Font.ITALIC, 11)); info.setForeground(Theme.TEXT_LIGHT);
        info.setBorder(new EmptyBorder(5, 10, 5, 10));
        info.setBackground(new Color(240, 253, 244)); info.setOpaque(true);

        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(info, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void loadPayments() {
        try {
            tableModel.setRowCount(0);
            List<Payment> list = paymentDAO.getAllPayments();
            for (Payment p : list) {
                tableModel.addRow(new Object[]{
                    p.getPaymentId(), p.getBookingId(),
                    String.format("%.2f", p.getAmount()),
                    p.getPaymentMode(), p.getPaymentDate(), p.isVerified() ? "Verified" : "Awaiting verification", p.getRemarks()
                });
            }
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage()); }
    }

    private JButton btn(String t, Color bg) {
        JButton b = new JButton(t); b.setFont(new Font("Segoe UI", Font.BOLD, 12));
        b.setBackground(bg); b.setForeground(WHITE); b.setFocusPainted(false); b.setBorderPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setBorder(new EmptyBorder(6, 12, 6, 12));
        return b;
    }
}
