package com.vrms.gui;

import com.vrms.dao.BookingDAO;
import com.vrms.dao.CustomerDAO;
import com.vrms.dao.VehicleDAO;
import com.vrms.model.Booking;
import com.vrms.model.Customer;
import com.vrms.model.Vehicle;
import com.vrms.util.BillGenerator;
import com.vrms.util.PricingEngine;
import com.vrms.util.VRMSException;

import javax.swing.*;
import java.awt.*;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Booking actions shared by the admin and staff booking screens, so the two screens
 * behave identically (complete with late fine, cancel, confirm pick-up, show bill).
 * All business rules and permission checks are in BookingDAO; this class only asks the user
 * for confirmation and reports the outcome.
 */
final class BookingActions {

    private BookingActions() {}

    /** @return true if the booking list should be reloaded */
    static boolean complete(Component parent, Booking b) {
        if (!"Confirmed".equals(b.getStatus())) {
            JOptionPane.showMessageDialog(parent, "Only 'Confirmed' bookings can be completed.", "Not allowed", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        JTextField txtReturnDate = new JTextField(LocalDate.now().toString(), 12);
        JPanel panel = new JPanel(new GridLayout(2, 2, 8, 8));
        panel.add(new JLabel("Expected Return:")); panel.add(new JLabel(b.getToDate()));
        panel.add(new JLabel("Actual Return Date (YYYY-MM-DD):")); panel.add(txtReturnDate);
        int res = JOptionPane.showConfirmDialog(parent, panel, "Complete Booking & Return Vehicle",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res != JOptionPane.OK_OPTION) return false;

        String actualReturn = txtReturnDate.getText().trim();
        try {
            // Preview only - the DAO recalculates the fine itself.
            PricingEngine.LateFineResult fine = PricingEngine.calculateLateFine(
                    b.getToDate(), actualReturn, PricingEngine.LATE_FINE_PER_DAY);
            String msg = fine.isLate
                ? String.format(Locale.ENGLISH,
                    "LATE RETURN\n----------------------------------\n  Expected return : %s\n  Actual return   : %s\n" +
                    "  Extra days      : %d\n  Fine per day    : Rs.%.2f\n  TOTAL FINE      : Rs.%.2f\n" +
                    "----------------------------------\nThe fine is added to the balance due.\nConfirm completion?",
                    b.getToDate(), actualReturn, fine.extraDays, PricingEngine.LATE_FINE_PER_DAY, fine.totalFine)
                : "On-time return on " + actualReturn + ".\nNo late fine applies.\n\nConfirm completion?";
            int confirm = JOptionPane.showConfirmDialog(parent, msg, "Confirm Return",
                    JOptionPane.YES_NO_OPTION, fine.isLate ? JOptionPane.WARNING_MESSAGE : JOptionPane.QUESTION_MESSAGE);
            if (confirm != JOptionPane.YES_OPTION) return false;

            new BookingDAO().completeBookingWithFine(b.getBookingId(), actualReturn);
            JOptionPane.showMessageDialog(parent,
                "Booking #" + b.getBookingId() + " completed. The vehicle is available again.\n" +
                (fine.isLate ? String.format(Locale.ENGLISH, "Late fine of Rs.%.2f applied.", fine.totalFine) : "No fine applied."),
                "Completed", JOptionPane.INFORMATION_MESSAGE);
            return true;
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(parent, ex.getMessage(), "Cannot complete booking", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(parent, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
        return false;
    }

    static boolean cancel(Component parent, Booking b) {
        if (!"Confirmed".equals(b.getStatus()) && !"Pending".equals(b.getStatus())) {
            JOptionPane.showMessageDialog(parent, "Only Confirmed/Pending bookings can be cancelled.", "Not allowed", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        int confirm = JOptionPane.showConfirmDialog(parent,
            String.format(Locale.ENGLISH,
                "Cancel Booking #%d?\nCustomer: %s\nVehicle: %s\n\nPayments recorded for this booking: Rs.%.2f\n" +
                "This system does not process refunds - settle any refund with the customer separately.",
                b.getBookingId(), b.getCustomerName(), b.getVehicleName(), b.getDeclaredTotal()),
            "Confirm Cancellation", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return false;
        try {
            new BookingDAO().cancelBooking(b.getBookingId());
            JOptionPane.showMessageDialog(parent, "Booking #" + b.getBookingId() + " cancelled. The vehicle is available again.",
                    "Cancelled", JOptionPane.INFORMATION_MESSAGE);
            return true;
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(parent, ex.getMessage(), "Cannot cancel booking", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(parent, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
        return false;
    }

    static boolean pickup(Component parent, Booking b) {
        if (!"Confirmed".equals(b.getStatus())) {
            JOptionPane.showMessageDialog(parent, "Only Confirmed bookings can be picked up.", "Not allowed", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        int confirm = JOptionPane.showConfirmDialog(parent,
            "Confirm vehicle hand-over for Booking #" + b.getBookingId() + "\nCustomer: " + b.getCustomerName() +
            "\nVehicle: " + b.getVehicleName() + "\n\nThis records that the customer has collected the vehicle.",
            "Confirm Pickup", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return false;
        try {
            new BookingDAO().confirmPickup(b.getBookingId());
            JOptionPane.showMessageDialog(parent, "Pick-up recorded for Booking #" + b.getBookingId() + ".",
                    "Pickup Confirmed", JOptionPane.INFORMATION_MESSAGE);
            return true;
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(parent, ex.getMessage(), "Cannot confirm pickup", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(parent, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
        return false;
    }

    static void showBill(Component parent, Booking b) {
        try {
            Customer c = new CustomerDAO().getCustomerById(b.getCustomerId());
            Vehicle  v = new VehicleDAO().getVehicleById(b.getVehicleId());
            if (c == null || v == null) {
                JOptionPane.showMessageDialog(parent, "Could not load the booking details.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            JTextArea area = new JTextArea(BillGenerator.generateBill(b, c, v));
            area.setFont(new Font("Courier New", Font.PLAIN, 12));
            area.setEditable(false);
            JScrollPane sp = new JScrollPane(area);
            sp.setPreferredSize(new Dimension(580, 480));
            JOptionPane.showMessageDialog(parent, sp, "Bill #" + b.getBookingId(), JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(parent, "Database error:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
