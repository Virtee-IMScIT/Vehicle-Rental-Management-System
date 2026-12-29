package com.vrms.gui;

import com.vrms.dao.UserDAO;
import com.vrms.util.PasswordUtil;
import com.vrms.util.VRMSException;

import javax.swing.*;
import java.awt.*;
import java.sql.SQLException;
import java.util.Arrays;

/** "Change my password" prompt for the logged-in user (requires the current password). */
final class ChangePasswordDialog {

    private ChangePasswordDialog() {}

    static void show(Component parent) {
        JPasswordField cur = new JPasswordField(16);
        JPasswordField nw  = new JPasswordField(16);
        JPasswordField cf  = new JPasswordField(16);
        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.add(new JLabel("Current password:")); form.add(cur);
        form.add(new JLabel("New password:"));     form.add(nw);
        form.add(new JLabel("Confirm new password:")); form.add(cf);
        JLabel hint = new JLabel("At least 8 characters, with letters and digits.");
        hint.setFont(hint.getFont().deriveFont(Font.ITALIC, 11f));

        JPanel box = new JPanel(new BorderLayout(0, 8));
        box.add(form, BorderLayout.CENTER);
        box.add(hint, BorderLayout.SOUTH);

        if (JOptionPane.showConfirmDialog(parent, box, "Change My Password",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;

        char[] c = cur.getPassword(), n = nw.getPassword(), f = cf.getPassword();
        try {
            if (!Arrays.equals(n, f)) throw new VRMSException("New passwords do not match!");
            new UserDAO().changeOwnPassword(c, n);
            JOptionPane.showMessageDialog(parent, "Password changed successfully.", "Done", JOptionPane.INFORMATION_MESSAGE);
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(parent, ex.getMessage(), "Cannot change password", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(parent, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        } finally {
            PasswordUtil.wipe(c); PasswordUtil.wipe(n); PasswordUtil.wipe(f);
        }
    }
}
