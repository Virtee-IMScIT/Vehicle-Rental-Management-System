package com.vrms.util;

import com.vrms.model.Booking;
import com.vrms.model.Customer;
import com.vrms.model.Vehicle;

public class BillGenerator {

    public static String generateBill(Booking b, Customer c, Vehicle v) {
        StringBuilder bill = new StringBuilder();
        String line  = "=".repeat(56);
        String dline = "-".repeat(56);

        bill.append(line).append("\n");
        bill.append("      VEHICLE RENTAL MANAGEMENT SYSTEM\n");
        bill.append("             RENTAL BILL (DEMO SYSTEM)\n");
        bill.append(line).append("\n");
        bill.append(String.format(java.util.Locale.ENGLISH, "  Booking ID    : #%d\n", b.getBookingId()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  Bill Date     : %s\n",
                b.getBookingDate() != null ? b.getBookingDate().substring(0,10)
                                           : java.time.LocalDate.now()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  Status        : %s\n", b.getStatus()));
        bill.append(dline).append("\n");

        // Customer
        bill.append("  CUSTOMER DETAILS\n").append(dline).append("\n");
        bill.append(String.format(java.util.Locale.ENGLISH, "  Name          : %s\n", c.getFullName()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  Phone         : %s\n", c.getPhone()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  Email         : %s\n", c.getEmail()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  License No    : %s\n", c.getLicenseNo()));
        bill.append(dline).append("\n");

        // Vehicle
        bill.append("  VEHICLE DETAILS\n").append(dline).append("\n");
        bill.append(String.format(java.util.Locale.ENGLISH, "  Vehicle ID    : %s\n", v.getVehicleId()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  Vehicle       : %s\n", v.getVehicleName()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  Type          : %s\n", v.getVehicleType()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  Brand/Model   : %s %s (%d)\n", v.getBrand(), v.getModel(), v.getYear()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  Fuel          : %s\n", v.getFuelType()));
        bill.append(dline).append("\n");

        // Rental period
        bill.append("  RENTAL PERIOD\n").append(dline).append("\n");
        bill.append(String.format(java.util.Locale.ENGLISH, "  From          : %s\n", b.getFromDate()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  To (Expected) : %s\n", b.getToDate()));
        if (b.getActualReturnDate() != null && !b.getActualReturnDate().isEmpty())
            bill.append(String.format(java.util.Locale.ENGLISH, "  Actual Return : %s\n", b.getActualReturnDate()));
        bill.append(String.format(java.util.Locale.ENGLISH, "  Booked Days   : %d day(s)\n", b.getNumDays()));
        bill.append(dline).append("\n");

        // Pricing breakdown
        bill.append("  PRICING BREAKDOWN\n").append(dline).append("\n");
        double baseRent = b.getBaseRent() > 0 ? b.getBaseRent() : v.getRentPerDay() * b.getNumDays();
        bill.append(String.format(java.util.Locale.ENGLISH, "  Base Rent     : ₹%.2f × %d = ₹%.2f\n",
                v.getRentPerDay(), b.getNumDays(), baseRent));

        if (b.getWeekendSurcharge() > 0)
            bill.append(String.format(java.util.Locale.ENGLISH, "  Weekend (+)   : ₹%.2f (weekend days in period)\n",
                    b.getWeekendSurcharge()));
        if (b.getLongRentalDiscount() > 0)
            bill.append(String.format(java.util.Locale.ENGLISH, "  Long Rental(-): -₹%.2f (%.0f%% off for >%d days)\n",
                    b.getLongRentalDiscount(), PricingEngine.LONG_RENTAL_DISCOUNT_PCT,
                    PricingEngine.LONG_RENTAL_MIN_DAYS));

        bill.append(String.format(java.util.Locale.ENGLISH, "  Total Rent    : ₹%.2f\n", b.getTotalRent()));

        // Late fine
        if (b.getLateFine() > 0) {
            bill.append(dline).append("\n");
            bill.append("  ⚠  LATE RETURN FINE\n").append(dline).append("\n");
            bill.append(String.format(java.util.Locale.ENGLISH, "  Extra Days    : %d day(s)\n", b.getExtraDays()));
            bill.append(String.format(java.util.Locale.ENGLISH, "  Fine/Day      : ₹%.2f\n", PricingEngine.LATE_FINE_PER_DAY));
            bill.append(String.format(java.util.Locale.ENGLISH, "  Total Fine    : ₹%.2f\n", b.getLateFine()));
        }

        bill.append(dline).append("\n");
        bill.append("  PAYMENT SUMMARY\n").append(dline).append("\n");
        bill.append(String.format(java.util.Locale.ENGLISH, "  Total Rent    : ₹%.2f\n", b.getTotalRent()));
        if (b.getLateFine() > 0)
            bill.append(String.format(java.util.Locale.ENGLISH, "  Late Fine     : ₹%.2f\n", b.getLateFine()));
        double grandTotal = b.getTotalRent() + b.getLateFine();
        double pending = Math.max(0, b.getDeclaredTotal() - b.getPaidTotal());
        bill.append(String.format(java.util.Locale.ENGLISH, "  Paid (verified): ₹%.2f\n", b.getPaidTotal()));
        if (pending > 0.004)
            bill.append(String.format(java.util.Locale.ENGLISH, "  Awaiting verification: ₹%.2f (not yet counted)\n", pending));
        double balanceDue = "Cancelled".equals(b.getStatus()) ? 0 : grandTotal - b.getPaidTotal();
        bill.append(String.format(java.util.Locale.ENGLISH, "  Balance Due   : ₹%.2f\n", Math.max(0, balanceDue)));
        bill.append(line).append("\n");
        bill.append("     Thank you for choosing our services!\n");
        bill.append("     Drive safe and enjoy your journey.\n");
        bill.append("  Demo project output - not a tax invoice.\n");
        bill.append(line).append("\n");
        return bill.toString();
    }
}
