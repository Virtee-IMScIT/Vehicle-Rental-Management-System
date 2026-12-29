package com.vrms.gui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * DEMONSTRATION UPI payment dialog.
 *
 * It does NOT move money and cannot verify that a payment happened. It shows the payment details
 * (including a standard upi://pay link that can be copied) and lets the user DECLARE that they paid.
 * The caller stores such a declaration as an UNVERIFIED payment that staff must confirm.
 * (No QR image is drawn: a scannable QR would need a QR library, which is not bundled.)
 */
public class UpiQrDialog extends JDialog {

    private boolean declared = false;

    public UpiQrDialog(Window parent, String payeeUpiId, String payeeName, double amount, String note) {
        super(parent, "UPI Payment (Demo)", ModalityType.APPLICATION_MODAL);
        setMinimumSize(new Dimension(460, 460));
        setSize(480, 500);
        setLocationRelativeTo(parent);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        String link = buildUpiLink(payeeUpiId, payeeName, amount, note);

        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBackground(Color.WHITE);
        root.setBorder(new EmptyBorder(0, 0, 14, 0));

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.SIDEBAR_BG);
        header.setBorder(new EmptyBorder(14, 20, 14, 20));
        JLabel title = new JLabel("UPI Payment  -  DEMONSTRATION");
        title.setFont(new Font("Segoe UI", Font.BOLD, 16));
        title.setForeground(Color.WHITE);
        header.add(title, BorderLayout.WEST);
        root.add(header, BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBackground(Color.WHITE);
        body.setBorder(new EmptyBorder(4, 24, 0, 24));

        JTextArea warn = new JTextArea(
            "This is a demo. No real money is transferred and this application cannot check whether " +
            "a UPI payment was made.\nChoosing \"I have paid\" only records YOUR DECLARATION. " +
            "It stays 'awaiting verification' until staff confirm it, and does not reduce your balance until then.");
        styleNote(warn, new Color(254, 243, 199), new Color(120, 53, 15));
        body.add(warn);
        body.add(Box.createVerticalStrut(12));

        body.add(row("Pay to (demo ID)", payeeUpiId));
        body.add(row("Payee name", payeeName));
        body.add(row("Amount", String.format(Locale.ENGLISH, "₹ %.2f", amount)));
        body.add(Box.createVerticalStrut(10));

        JLabel l = new JLabel("UPI payment link (copy into a UPI app):");
        l.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(l);
        JTextArea linkArea = new JTextArea(link);
        linkArea.setLineWrap(true);
        linkArea.setEditable(false);
        linkArea.setRows(3);
        linkArea.setFont(new Font("Consolas", Font.PLAIN, 12));
        JScrollPane sp = new JScrollPane(linkArea);
        sp.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(sp);
        root.add(body, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        btns.setBackground(Color.WHITE);
        JButton copy = new JButton("Copy link");
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(link), null));
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dispose());
        JButton paid = new JButton("I have paid (record as unverified)");
        paid.setBackground(new Color(5, 150, 105));
        paid.setForeground(Color.WHITE);
        paid.addActionListener(e -> { declared = true; dispose(); });
        btns.add(copy); btns.add(cancel); btns.add(paid);
        btns.setBorder(new EmptyBorder(0, 20, 0, 20));
        root.add(btns, BorderLayout.SOUTH);

        setContentPane(root);
    }

    /** true only if the user pressed "I have paid" (a declaration, not proof of payment). */
    public boolean isDeclared() { return declared; }

    static String buildUpiLink(String pa, String pn, double amount, String note) {
        return "upi://pay?pa=" + enc(pa) + "&pn=" + enc(pn)
                + "&am=" + String.format(Locale.ENGLISH, "%.2f", amount)
                + "&cu=INR&tn=" + enc(note == null ? "Vehicle rental advance" : note);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static void styleNote(JTextArea a, Color bg, Color fg) {
        a.setLineWrap(true); a.setWrapStyleWord(true); a.setEditable(false);
        a.setBackground(bg); a.setForeground(fg);
        a.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        a.setBorder(new EmptyBorder(8, 10, 8, 10));
        a.setAlignmentX(Component.LEFT_ALIGNMENT);
    }

    private JPanel row(String label, String value) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(Color.WHITE);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        JLabel a = new JLabel(label);
        a.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        a.setForeground(Color.GRAY);
        JLabel b = new JLabel(value);
        b.setFont(new Font("Segoe UI", Font.BOLD, 13));
        p.add(a, BorderLayout.WEST);
        p.add(b, BorderLayout.EAST);
        return p;
    }
}
