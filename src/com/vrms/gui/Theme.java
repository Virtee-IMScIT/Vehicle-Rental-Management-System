package com.vrms.gui;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;

/**
 * VRMS Design System — v3.0
 * All colors, fonts, and component builders in one place.
 * Change here → changes everywhere.
 */
public class Theme {

    // ── Color Palette ────────────────────────────────────────
    public static final Color SIDEBAR_BG   = new Color(15, 23, 42);      // dark navy
    public static final Color SIDEBAR_TEXT = new Color(148, 163, 184);
    public static final Color SIDEBAR_SEL  = new Color(30, 41, 59);
    public static final Color SIDEBAR_ACC  = new Color(99, 102, 241);    // indigo

    public static final Color TOPBAR_BG    = new Color(255, 255, 255);
    public static final Color PAGE_BG      = new Color(241, 245, 249);
    public static final Color CARD_BG      = new Color(255, 255, 255);
    public static final Color BORDER_CLR   = new Color(226, 232, 240);
    public static final Color TEXT_DARK    = new Color(15, 23, 42);
    public static final Color TEXT_MID     = new Color(71, 85, 105);
    public static final Color TEXT_LIGHT   = new Color(148, 163, 184);

    // Accent colours per role/module
    public static final Color BLUE         = new Color(59, 130, 246);
    public static final Color GREEN        = new Color(16, 185, 129);
    public static final Color ORANGE       = new Color(245, 158, 11);
    public static final Color RED          = new Color(239, 68, 68);
    public static final Color PURPLE       = new Color(139, 92, 246);
    public static final Color TEAL         = new Color(20, 184, 166);
    public static final Color INDIGO       = new Color(99, 102, 241);
    public static final Color PINK         = new Color(236, 72, 153);

    public static final Color WHITE        = Color.WHITE;
    public static final Color SUCCESS_BG   = new Color(240, 253, 244);
    public static final Color WARNING_BG   = new Color(255, 251, 235);
    public static final Color ERROR_BG     = new Color(254, 242, 242);

    // ── Fonts ────────────────────────────────────────────────
    public static final Font F_TITLE    = new Font("Segoe UI", Font.BOLD, 20);
    public static final Font F_HEADING  = new Font("Segoe UI", Font.BOLD, 15);
    public static final Font F_SUBHEAD  = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font F_BODY     = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font F_SMALL    = new Font("Segoe UI", Font.PLAIN, 11);
    public static final Font F_BOLD_SM  = new Font("Segoe UI", Font.BOLD, 11);
    public static final Font F_LABEL    = new Font("Segoe UI", Font.BOLD, 12);
    public static final Font F_MONO     = new Font("Courier New", Font.PLAIN, 12);
    public static final Font F_NUM_LG   = new Font("Segoe UI", Font.BOLD, 28);
    public static final Font F_BTN      = new Font("Segoe UI", Font.BOLD, 12);

    // ── Component Builders ───────────────────────────────────

    /** Solid filled button */
    public static JButton btn(String text, Color bg) {
        JButton b = new JButton(text);
        b.setFont(F_BTN); b.setBackground(bg); b.setForeground(WHITE);
        b.setFocusPainted(false); b.setBorderPainted(false); b.setOpaque(true);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(new EmptyBorder(7, 16, 7, 16));
        b.addMouseListener(new MouseAdapter() {
            Color orig = bg;
            public void mouseEntered(MouseEvent e) { b.setBackground(bg.darker()); }
            public void mouseExited (MouseEvent e) { b.setBackground(orig); }
        });
        return b;
    }

    /** Outlined/ghost button */
    public static JButton btnOutline(String text, Color color) {
        JButton b = new JButton(text);
        b.setFont(F_BTN); b.setBackground(WHITE); b.setForeground(color);
        b.setFocusPainted(false); b.setOpaque(true);
        b.setBorder(new CompoundBorder(BorderFactory.createLineBorder(color, 1), new EmptyBorder(6, 15, 6, 15)));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { b.setBackground(new Color(color.getRed(), color.getGreen(), color.getBlue(), 20)); }
            public void mouseExited (MouseEvent e) { b.setBackground(WHITE); }
        });
        return b;
    }

    /** Styled text field */
    public static JTextField field(String placeholder) {
        JTextField f = new JTextField();
        f.setFont(F_BODY);
        f.setForeground(TEXT_DARK);
        f.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(BORDER_CLR, 1),
            new EmptyBorder(8, 12, 8, 12)
        ));
        f.setPreferredSize(new Dimension(0, 38));
        return f;
    }

    /** Styled password field */
    public static JPasswordField passField() {
        JPasswordField f = new JPasswordField();
        f.setFont(F_BODY);
        f.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(BORDER_CLR, 1),
            new EmptyBorder(8, 12, 8, 12)
        ));
        f.setPreferredSize(new Dimension(0, 38));
        return f;
    }

    /** Styled combo box */
    public static JComboBox<String> combo(String[] items) {
        JComboBox<String> c = new JComboBox<>(items);
        c.setFont(F_BODY);
        c.setBackground(WHITE);
        c.setBorder(BorderFactory.createLineBorder(BORDER_CLR));
        c.setPreferredSize(new Dimension(0, 36));
        return c;
    }

    /** Form label */
    public static JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setFont(F_LABEL);
        l.setForeground(TEXT_MID);
        return l;
    }

    /** Section heading */
    public static JLabel heading(String text, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(F_HEADING);
        l.setForeground(color);
        return l;
    }

    /** Stat card for dashboard */
    public static JPanel statCard(String title, String value, String sub, Color accent) {
        JPanel card = new JPanel(new BorderLayout(0, 4));
        card.setBackground(CARD_BG);
        card.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(BORDER_CLR, 1),
            new EmptyBorder(18, 20, 18, 20)
        ));

        JPanel topAccent = new JPanel();
        topAccent.setBackground(accent);
        topAccent.setPreferredSize(new Dimension(0, 4));

        JLabel valLbl = new JLabel(value);
        valLbl.setFont(F_NUM_LG);
        valLbl.setForeground(accent);

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(F_BOLD_SM);
        titleLbl.setForeground(TEXT_MID);

        JLabel subLbl = new JLabel(sub);
        subLbl.setFont(F_SMALL);
        subLbl.setForeground(TEXT_LIGHT);

        JPanel textPanel = new JPanel();
        textPanel.setBackground(CARD_BG);
        textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
        textPanel.add(valLbl);
        textPanel.add(Box.createVerticalStrut(3));
        textPanel.add(titleLbl);
        textPanel.add(subLbl);

        card.add(topAccent, BorderLayout.NORTH);
        card.add(textPanel, BorderLayout.CENTER);
        return card;
    }

    /** Module card for dashboard grid */
    public static JPanel moduleCard(String icon, String title, String desc, Color color, ActionListener action) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(CARD_BG);
        card.setBorder(new CompoundBorder(
            BorderFactory.createLineBorder(BORDER_CLR, 1),
            new EmptyBorder(20, 20, 16, 20)
        ));
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        // Left color bar
        JPanel bar = new JPanel();
        bar.setBackground(color);
        bar.setPreferredSize(new Dimension(5, 0));

        // Icon circle
        JLabel iconLbl = new JLabel(icon, SwingConstants.CENTER);
        iconLbl.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 28));
        iconLbl.setOpaque(true);
        iconLbl.setBackground(new Color(color.getRed(), color.getGreen(), color.getBlue(), 25));
        iconLbl.setBorder(new EmptyBorder(8, 8, 8, 8));
        iconLbl.setPreferredSize(new Dimension(52, 52));

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(F_SUBHEAD); titleLbl.setForeground(TEXT_DARK);

        JLabel descLbl = new JLabel("<html><div style='width:130px;color:#64748b'>" + desc + "</div></html>");
        descLbl.setFont(F_SMALL);

        JButton openBtn = btn("Open →", color);
        openBtn.setFont(new Font("Segoe UI", Font.BOLD, 11));
        openBtn.setBorder(new EmptyBorder(5, 12, 5, 12));
        openBtn.addActionListener(action);

        JPanel content = new JPanel();
        content.setBackground(CARD_BG);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(new EmptyBorder(0, 12, 0, 0));
        titleLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        descLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        openBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(titleLbl);
        content.add(Box.createVerticalStrut(5));
        content.add(descLbl);
        content.add(Box.createVerticalStrut(12));
        content.add(openBtn);

        JPanel inner = new JPanel(new BorderLayout(12, 0));
        inner.setBackground(CARD_BG);
        inner.add(iconLbl, BorderLayout.WEST);
        inner.add(content, BorderLayout.CENTER);

        card.add(bar, BorderLayout.WEST);
        card.add(inner, BorderLayout.CENTER);

        card.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                card.setBackground(new Color(248, 250, 255));
                inner.setBackground(new Color(248, 250, 255));
                content.setBackground(new Color(248, 250, 255));
            }
            public void mouseExited(MouseEvent e) {
                card.setBackground(CARD_BG); inner.setBackground(CARD_BG); content.setBackground(CARD_BG);
            }
        });
        return card;
    }

    /** Standard page header bar */
    public static JPanel pageHeader(String icon, String title, String subtitle, Color color) {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(color);
        header.setPreferredSize(new Dimension(0, 60));
        header.setBorder(new EmptyBorder(0, 22, 0, 22));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.setBackground(color);
        left.setBorder(new EmptyBorder(10, 0, 10, 0));

        JLabel iconLbl = new JLabel(icon);
        iconLbl.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 22));
        iconLbl.setForeground(WHITE);

        JPanel textPanel = new JPanel();
        textPanel.setBackground(color);
        textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(F_HEADING); titleLbl.setForeground(WHITE);
        JLabel subLbl = new JLabel(subtitle);
        subLbl.setFont(F_SMALL); subLbl.setForeground(new Color(255,255,255,180));
        textPanel.add(titleLbl); textPanel.add(subLbl);

        left.add(iconLbl); left.add(textPanel);
        header.add(left, BorderLayout.WEST);
        return header;
    }

    /** Styled table */
    public static void styleTable(JTable table, Color headerColor) {
        table.setFont(F_BODY);
        table.setRowHeight(32);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setSelectionBackground(new Color(238, 242, 255));
        table.setSelectionForeground(TEXT_DARK);
        table.setGridColor(BORDER_CLR);
        table.setFillsViewportHeight(true);
        table.setBackground(CARD_BG);

        JTableHeader hdr = table.getTableHeader();
        hdr.setFont(F_BOLD_SM);
        hdr.setBackground(headerColor);
        hdr.setForeground(WHITE);
        hdr.setBorder(BorderFactory.createEmptyBorder());
        hdr.setPreferredSize(new Dimension(0, 36));
        hdr.setReorderingAllowed(false);

        // Stripe alternate rows
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel, boolean foc, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, val, sel, foc, row, col);
                if (!sel) c.setBackground(row % 2 == 0 ? CARD_BG : new Color(248, 250, 252));
                c.setForeground(TEXT_DARK);
                ((JLabel)c).setBorder(new EmptyBorder(0, 10, 0, 10));
                return c;
            }
        });
    }

    /** Toolbar panel */
    public static JPanel toolbar() {
        JPanel t = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        t.setBackground(CARD_BG);
        t.setBorder(new CompoundBorder(
            new MatteBorder(0, 0, 1, 0, BORDER_CLR),
            new EmptyBorder(4, 12, 4, 12)
        ));
        return t;
    }

    /** Badge label */
    public static JLabel badge(String text, Color bg) {
        JLabel l = new JLabel(" " + text + " ");
        l.setFont(F_BOLD_SM); l.setForeground(WHITE); l.setOpaque(true);
        l.setBackground(bg); l.setBorder(new EmptyBorder(2, 6, 2, 6));
        return l;
    }

    /** Scroll pane with clean border */
    public static JScrollPane scroll(Component c) {
        JScrollPane sp = new JScrollPane(c);
        sp.setBorder(BorderFactory.createLineBorder(BORDER_CLR));
        sp.getViewport().setBackground(CARD_BG);
        return sp;
    }

    /** Info bar at bottom */
    public static JLabel infoBar(String text, Color bg) {
        JLabel l = new JLabel("  " + text);
        l.setFont(F_SMALL); l.setForeground(TEXT_MID);
        l.setOpaque(true); l.setBackground(bg);
        l.setBorder(new EmptyBorder(6, 12, 6, 12));
        return l;
    }
}
