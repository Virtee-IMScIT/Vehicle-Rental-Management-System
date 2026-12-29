package com.vrms.main;

import com.vrms.database.DBConnection;
import com.vrms.gui.LoginFrame;
import com.vrms.util.AccessDeniedException;

import javax.swing.*;

public class MainApp {
    public static void main(String[] args) {

        // ── Apply Look & Feel ────────────────────────────────
        try {
            UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
        } catch (Exception e) {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (Exception ignored) {}
        }

        // ── Last line of defence: unexpected errors / permission denials on the Swing thread ──
        Thread.setDefaultUncaughtExceptionHandler((t, ex) -> {
            String msg = ex instanceof AccessDeniedException
                    ? ex.getMessage()
                    : "An unexpected error occurred:\n" + ex.getClass().getSimpleName() + ": " + ex.getMessage();
            ex.printStackTrace();   // stack trace only; no credentials are ever part of exception text
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null, msg,
                    ex instanceof AccessDeniedException ? "Access Denied" : "Error",
                    ex instanceof AccessDeniedException ? JOptionPane.WARNING_MESSAGE : JOptionPane.ERROR_MESSAGE));
        });

        // ── Test DB connection BEFORE showing login ───────────
        String dbProblem = DBConnection.checkConnection();
        if (dbProblem != null) {
            JOptionPane.showMessageDialog(null,
                "Cannot connect to the database.\n\n" + dbProblem + "\n\n" +
                "See the 'Setup' section of README.md, then restart the application.",
                "Database Connection Failed",
                JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }

        // ── Launch Login ──────────────────────────────────────
        SwingUtilities.invokeLater(() -> {
            LoginFrame login = new LoginFrame();
            login.setVisible(true);
        });
    }
}
