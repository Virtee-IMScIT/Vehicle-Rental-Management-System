package com.vrms.util;

import java.time.DayOfWeek;
import java.time.LocalDate;

/**
 * PricingEngine — handles all pricing rules:
 *  1. Weekend surcharge  (+₹200 per weekend day in rental period)
 *  2. Long rental discount (10% off if days > 5)
 *  3. Late return fine  (extra days × penalty rate)
 */
public class PricingEngine {

    // ── Constants (easy to change for viva demo) ──────────
    public static final double WEEKEND_SURCHARGE_PER_DAY = 200.0; // ₹200 per Sat/Sun
    public static final double LONG_RENTAL_DISCOUNT_PCT  = 10.0;  // 10% off
    public static final int    LONG_RENTAL_MIN_DAYS      = 5;     // trigger after 5 days
    public static final double LATE_FINE_PER_DAY         = 500.0; // ₹500 per extra day

    /**
     * Calculate full pricing breakdown.
     * Returns a PriceResult with all components.
     */
    public static PriceResult calculate(double rentPerDay, int days, String fromDateStr) {
        PriceResult r = new PriceResult();
        r.rentPerDay = rentPerDay;
        r.days = days;

        // Base rent
        r.baseRent = rentPerDay * days;

        // Count weekend days in rental period
        try {
            LocalDate from = LocalDate.parse(fromDateStr);
            int weekendDays = 0;
            for (int i = 0; i < days; i++) {
                DayOfWeek dow = from.plusDays(i).getDayOfWeek();
                if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) weekendDays++;
            }
            r.weekendDays      = weekendDays;
            r.weekendSurcharge = weekendDays * WEEKEND_SURCHARGE_PER_DAY;
        } catch (Exception e) {
            r.weekendSurcharge = 0;
        }

        // Long rental discount
        if (days > LONG_RENTAL_MIN_DAYS) {
            r.discountPct    = LONG_RENTAL_DISCOUNT_PCT;
            r.discountAmount = r.baseRent * (LONG_RENTAL_DISCOUNT_PCT / 100.0);
        }

        // Round every money component to 2 decimals so stored values add up exactly
        r.baseRent       = round2(r.baseRent);
        r.discountAmount = round2(r.discountAmount);

        // Final total
        r.totalRent = round2(r.baseRent + r.weekendSurcharge - r.discountAmount);
        if (r.totalRent < 0) r.totalRent = 0;

        return r;
    }

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }

    /**
     * Calculate late return fine.
     * @param expectedReturnDate  the booked to_date
     * @param actualReturnDate    date the customer actually returned
     * @param rentPerDay          vehicle's rent per day
     * @return LateFineResult with extra days and fine amount
     */
    public static LateFineResult calculateLateFine(String expectedReturnDate,
                                                   String actualReturnDate,
                                                   double rentPerDay) {
        LateFineResult r = new LateFineResult();
        try {
            LocalDate expected = LocalDate.parse(expectedReturnDate);
            LocalDate actual   = LocalDate.parse(actualReturnDate);
            long extraDays = actual.toEpochDay() - expected.toEpochDay();
            if (extraDays > 0) {
                r.extraDays = (int) extraDays;
                r.finePerDay = LATE_FINE_PER_DAY;
                r.totalFine  = extraDays * LATE_FINE_PER_DAY;
                r.isLate     = true;
            }
        } catch (Exception ignored) {}
        return r;
    }

    /** Build a human-readable pricing breakdown string for bill/UI */
    public static String buildBreakdown(PriceResult r) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("  Base Rent        : ₹%.2f × %d days = ₹%.2f\n",
                r.rentPerDay, r.days, r.baseRent));
        if (r.weekendDays > 0)
            sb.append(String.format("  Weekend Surcharge: %d day(s) × ₹%.0f = +₹%.2f\n",
                    r.weekendDays, WEEKEND_SURCHARGE_PER_DAY, r.weekendSurcharge));
        if (r.discountAmount > 0)
            sb.append(String.format("  Long Rental (>%dd): %.0f%% discount = -₹%.2f\n",
                    LONG_RENTAL_MIN_DAYS, r.discountPct, r.discountAmount));
        sb.append(String.format("  ─────────────────────────────────────\n"));
        sb.append(String.format("  TOTAL RENT       : ₹%.2f\n", r.totalRent));
        return sb.toString();
    }

    // ── Inner result classes ────────────────────────────────
    public static class PriceResult {
        public double rentPerDay      = 0;
        public int    days            = 0;
        public double baseRent        = 0;
        public int    weekendDays     = 0;
        public double weekendSurcharge= 0;
        public double discountPct     = 0;
        public double discountAmount  = 0;
        public double totalRent       = 0;
    }

    public static class LateFineResult {
        public boolean isLate    = false;
        public int     extraDays = 0;
        public double  finePerDay= 0;
        public double  totalFine = 0;
    }
}
