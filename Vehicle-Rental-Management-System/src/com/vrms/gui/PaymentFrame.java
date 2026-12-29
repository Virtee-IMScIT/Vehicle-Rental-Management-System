package com.vrms.gui;

import com.vrms.dao.BookingDAO;
import com.vrms.dao.PaymentDAO;
import com.vrms.model.Booking;
import com.vrms.model.Payment;
import com.vrms.util.SessionManager;
import com.vrms.util.Validator;
import com.vrms.util.VRMSException;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.sql.SQLException;
import java.util.List;

/**
 * EXTRA FEATURE: Payment Tracking Module
 * Allows recording individual payments against bookings (Cash, Card, UPI, NetBanking).
 * Separate from advance payment — supports installment/partial payments.
 */
public class PaymentFrame extends JFrame {

    private JTable table;
    private DefaultTableModel tableModel;
    private PaymentDAO paymentDAO;
    private BookingDAO bookingDAO;
    private List<Payment> payments;

    private static final Color PRIMARY = new Color(16, 185, 129);
    private static final Color WHITE   = Color.WHITE;
    private static final Color BG      = Theme.PAGE_BG;

    public PaymentFrame() {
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

        paymentDAO = new PaymentDAO();
        bookingDAO = new BookingDAO();
        setTitle("Payment Tracking");
        setSize(1000, 540);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        initUI();
        loadPayments();
    }

    private JLabel lblTotal;

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(PRIMARY);
        header.setPreferredSize(new Dimension(0, 55));
        header.setBorder(new EmptyBorder(0, 20, 0, 20));
        JLabel title = new JLabel("💳  Payment Tracking Module");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16));
        title.setForeground(WHITE);
        header.add(title, BorderLayout.WEST);

        lblTotal = new JLabel("", SwingConstants.RIGHT);
        lblTotal.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblTotal.setForeground(new Color(200, 255, 230));
        header.add(lblTotal, BorderLayout.EAST);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        toolbar.setBackground(WHITE);
        toolbar.setBorder(new MatteBorder(0, 0, 1, 0, Theme.BORDER_CLR));

        JButton btnAdd     = btn("➕ Record Payment", PRIMARY);
        JButton btnVerify  = btn("✔ Verify Selected", new Color(37, 99, 235));
        JButton btnReject  = btn("✖ Reject Unverified", new Color(220, 38, 38));
        JButton btnRefresh = btn("🔄 Refresh", new Color(107, 114, 128));
        toolbar.add(btnAdd); toolbar.add(btnVerify); toolbar.add(btnReject); toolbar.add(btnRefresh);

        String[] cols = {"Payment #", "Booking ID", "Amount (₹)", "Mode", "Date & Time", "Recorded By", "Status", "Remarks"};
        tableModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(tableModel);
        table.setRowHeight(28);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        table.getTableHeader().setBackground(PRIMARY);
        table.getTableHeader().setForeground(WHITE);
        table.setSelectionBackground(new Color(209, 250, 229));
        table.setGridColor(Theme.BORDER_CLR);
        table.setAutoCreateRowSorter(true);

        table.getColumnModel().getColumn(3).setCellRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel, boolean foc, int r, int c) {
                Component comp = super.getTableCellRendererComponent(t, val, sel, foc, r, c);
                String v = val != null ? val.toString() : "";
                switch (v) {
                    case "Cash":       comp.setForeground(new Color(5, 150, 105));  break;
                    case "UPI":        comp.setForeground(new Color(37, 99, 235));  break;
                    case "Card":       comp.setForeground(new Color(124, 58, 237)); break;
                    case "NetBanking": comp.setForeground(new Color(234, 88, 12)); break;
                    default:           comp.setForeground(Color.GRAY);
                }
                ((JLabel) comp).setHorizontalAlignment(SwingConstants.CENTER);
                ((JLabel) comp).setFont(((JLabel) comp).getFont().deriveFont(Font.BOLD));
                return comp;
            }
        });
        table.getColumnModel().getColumn(6).setCellRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel, boolean foc, int r, int c) {
                Component comp = super.getTableCellRendererComponent(t, val, sel, foc, r, c);
                boolean ok = "Verified".equals(val);
                comp.setForeground(ok ? new Color(5, 150, 105) : new Color(180, 83, 9));
                ((JLabel) comp).setFont(((JLabel) comp).getFont().deriveFont(Font.BOLD));
                return comp;
            }
        });

        btnAdd.addActionListener(e -> recordPayment());
        btnVerify.addActionListener(e -> verifySelected());
        btnReject.addActionListener(e -> rejectSelected());
        btnRefresh.addActionListener(e -> { loadPayments(); refreshTotals(); });

        JPanel center = new JPanel(new BorderLayout());
        center.add(toolbar, BorderLayout.NORTH);
        center.add(new JScrollPane(table), BorderLayout.CENTER);

        JLabel info = new JLabel("  Cash, Card, UPI and NetBanking payments are recorded by staff. Customer-declared advances stay 'Awaiting verification' until verified here.");
        info.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        info.setForeground(Theme.TEXT_MID);
        info.setBorder(new EmptyBorder(5, 10, 5, 10));
        info.setBackground(new Color(236, 253, 245)); info.setOpaque(true);

        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(info, BorderLayout.SOUTH);
        setContentPane(root);
        refreshTotals();
    }

    private void refreshTotals() {
        try {
            lblTotal.setText(String.format("  Verified: ₹%,.2f   |   Awaiting verification: ₹%,.2f  ",
                    paymentDAO.getTotalCollected(), paymentDAO.getTotalPendingVerification()));
        } catch (SQLException ex) {
            lblTotal.setText("  (totals unavailable)  ");
        }
    }

    private void loadPayments() {
        try {
            tableModel.setRowCount(0);
            payments = paymentDAO.getAllPayments();
            if (payments.isEmpty()) {
                tableModel.addRow(new Object[]{"", "", "", "", "No payments recorded yet.", "", "", ""});
                return;
            }
            for (Payment p : payments) {
                tableModel.addRow(new Object[]{
                    p.getPaymentId(), p.getBookingId(),
                    String.format("%.2f", p.getAmount()),
                    p.getPaymentMode(), p.getPaymentDate(),
                    p.getReceivedByName(), p.isVerified() ? "Verified" : "Awaiting verification", p.getRemarks()
                });
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** @return the selected payment, or null (after telling the user) */
    private Payment selectedPayment() {
        int row = table.getSelectedRow();
        if (row < 0 || payments == null || payments.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please select a payment first.", "No selection", JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        return payments.get(table.convertRowIndexToModel(row));
    }

    private void verifySelected() {
        Payment p = selectedPayment();
        if (p == null) return;
        if (p.isVerified()) { JOptionPane.showMessageDialog(this, "This payment is already verified."); return; }
        int c = JOptionPane.showConfirmDialog(this,
            String.format("Confirm that you really received ₹%.2f (%s) for booking #%d?\nThis reduces the booking's balance due.",
                p.getAmount(), p.getPaymentMode(), p.getBookingId()),
            "Verify Payment", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (c != JOptionPane.YES_OPTION) return;
        try {
            paymentDAO.verifyPayment(p.getPaymentId());
            loadPayments(); refreshTotals();
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot verify", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void rejectSelected() {
        Payment p = selectedPayment();
        if (p == null) return;
        if (p.isVerified()) { JOptionPane.showMessageDialog(this, "Verified payments cannot be removed."); return; }
        int c = JOptionPane.showConfirmDialog(this,
            String.format("Reject the declared payment of ₹%.2f for booking #%d?\nIt will be removed because the money did not arrive.",
                p.getAmount(), p.getBookingId()),
            "Reject Payment", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (c != JOptionPane.YES_OPTION) return;
        try {
            paymentDAO.rejectUnverifiedPayment(p.getPaymentId());
            loadPayments(); refreshTotals();
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot reject", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void recordPayment() {
        try {
            // Confirmed bookings and Completed ones (a late fine may still be unpaid) with something left to pay.
            List<Booking> open = new java.util.ArrayList<>();
            for (Booking b : bookingDAO.getAllBookingsWithDetails())
                if (("Confirmed".equals(b.getStatus()) || "Completed".equals(b.getStatus()))
                        && b.getGrandTotal() - b.getDeclaredTotal() > 0.004) open.add(b);
            if (open.isEmpty()) {
                JOptionPane.showMessageDialog(this, "No bookings with an outstanding balance.", "Nothing to record", JOptionPane.INFORMATION_MESSAGE);
                return;
            }

            JComboBox<String> cmbBooking = new JComboBox<>();
            for (Booking b : open)
                cmbBooking.addItem(String.format("#%d - %s | %s | Outstanding: ₹%.2f", b.getBookingId(), b.getCustomerName(),
                        b.getStatus(), b.getGrandTotal() - b.getDeclaredTotal()));
            cmbBooking.setFont(new Font("Segoe UI", Font.PLAIN, 13));

            JTextField txtAmount = new JTextField();
            txtAmount.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            txtAmount.setBorder(new CompoundBorder(BorderFactory.createLineBorder(new Color(203,213,225)), new EmptyBorder(4,8,4,8)));
            cmbBooking.addActionListener(e -> {
                Booking sb = open.get(Math.max(0, cmbBooking.getSelectedIndex()));
                txtAmount.setText(String.format(java.util.Locale.ENGLISH, "%.2f", sb.getGrandTotal() - sb.getDeclaredTotal()));
            });
            Booking first = open.get(0);
            txtAmount.setText(String.format(java.util.Locale.ENGLISH, "%.2f", first.getGrandTotal() - first.getDeclaredTotal()));

            JComboBox<String> cmbMode = new JComboBox<>(new String[]{"Cash", "Card", "UPI", "NetBanking"});
            cmbMode.setFont(new Font("Segoe UI", Font.PLAIN, 13));

            JTextField txtRemarks = new JTextField();
            txtRemarks.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            txtRemarks.setBorder(new CompoundBorder(BorderFactory.createLineBorder(new Color(203,213,225)), new EmptyBorder(4,8,4,8)));

            JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
            form.setBorder(new EmptyBorder(12, 12, 12, 12));
            form.add(lbl("Booking *"));        form.add(cmbBooking);
            form.add(lbl("Amount (₹) *"));     form.add(txtAmount);
            form.add(lbl("Payment Mode *"));   form.add(cmbMode);
            form.add(lbl("Remarks"));          form.add(txtRemarks);

            int result = JOptionPane.showConfirmDialog(this, form,
                "Record New Payment (money actually received)", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) return;

            double amount = Validator.parseAmount(txtAmount.getText().trim(), "Amount");
            Booking selected = open.get(cmbBooking.getSelectedIndex());
            double outstanding = selected.getGrandTotal() - selected.getDeclaredTotal();
            if (amount <= 0) throw new VRMSException("Amount must be greater than 0.");
            if (amount > outstanding + 0.004)
                throw new VRMSException(String.format("Amount ₹%.2f is more than the outstanding ₹%.2f.", amount, outstanding));

            Payment p = new Payment();
            p.setBookingId(selected.getBookingId());
            p.setAmount(amount);
            p.setPaymentMode((String) cmbMode.getSelectedItem());
            p.setReceivedBy(SessionManager.getCurrentUser().getId());
            p.setRemarks(txtRemarks.getText().trim());
            p.setTxnRef(java.util.UUID.randomUUID().toString());

            paymentDAO.addPayment(p);     // validates the amount against the balance again, blocks duplicates, updates balance_due
            JOptionPane.showMessageDialog(this,
                "Payment of ₹" + String.format("%.2f", amount) + " recorded.\nMode: " + p.getPaymentMode(),
                "Payment Recorded", JOptionPane.INFORMATION_MESSAGE);
            loadPayments(); refreshTotals();
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot record payment", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JLabel lbl(String t) { JLabel l = new JLabel(t); l.setFont(new Font("Segoe UI", Font.BOLD, 12)); return l; }
    private JButton btn(String t, Color bg) { JButton b = new JButton(t); b.setFont(new Font("Segoe UI",Font.BOLD,12)); b.setBackground(bg); b.setForeground(WHITE); b.setFocusPainted(false); b.setBorderPainted(false); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setBorder(new EmptyBorder(6,12,6,12)); return b; }
}
