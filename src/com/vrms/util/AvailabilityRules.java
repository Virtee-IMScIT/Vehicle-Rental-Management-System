package com.vrms.util;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure date rules for vehicle availability (no database access, fully unit-tested).
 *
 * A BOOKING occupies the nights  from_date .. to_date-1  (half-open interval [from, to)),
 * so a vehicle returned on the 10th can be picked up by the next customer on the 10th.
 *
 * A MAINTENANCE job occupies the days start .. end, both INCLUSIVE; end == null means "no end known".
 */
public final class AvailabilityRules {

    private AvailabilityRules() {}

    /** Two bookings [aFrom,aTo) and [bFrom,bTo) clash if they share at least one night. */
    public static boolean bookingsOverlap(LocalDate aFrom, LocalDate aTo, LocalDate bFrom, LocalDate bTo) {
        return aFrom.isBefore(bTo) && aTo.isAfter(bFrom);
    }

    /** A maintenance window [mStart, mEnd] (mEnd null = open-ended) blocks a booking [from,to) if they share a day. */
    public static boolean maintenanceBlocks(LocalDate from, LocalDate to, LocalDate mStart, LocalDate mEnd) {
        boolean startsBeforeReturn = mStart.isBefore(to);
        boolean endsOnOrAfterPickup = (mEnd == null) || !mEnd.isBefore(from);
        return startsBeforeReturn && endsOnOrAfterPickup;
    }

    /**
     * Last blocked day of a maintenance job, or null when open-ended.
     * Completed jobs end on their real end date. Open jobs end on their expected end date,
     * but never earlier than today (a job that overran is still blocking the vehicle).
     */
    public static LocalDate maintenanceEnd(String status, LocalDate endDate, LocalDate expectedEnd, LocalDate today) {
        if ("Completed".equals(status)) return endDate;
        if (expectedEnd == null) return null;
        return expectedEnd.isBefore(today) ? today : expectedEnd;
    }

    /** The nights of a booking: from, from+1, ..., to-1. */
    public static List<LocalDate> nights(LocalDate from, LocalDate to) {
        List<LocalDate> list = new ArrayList<>();
        for (LocalDate d = from; d.isBefore(to); d = d.plusDays(1)) list.add(d);
        return list;
    }

    // ── whole-decision logic (used by dao.AvailabilityChecker after it has loaded the rows) ──

    /** A Pending/Confirmed booking of one vehicle. */
    public static final class BookedRange {
        public final int bookingId; public final LocalDate from, to;
        public BookedRange(int bookingId, LocalDate from, LocalDate to) { this.bookingId = bookingId; this.from = from; this.to = to; }
    }

    /** A maintenance job window; end == null means open-ended. */
    public static final class MaintenanceWindow {
        public final LocalDate start, end;
        public MaintenanceWindow(LocalDate start, LocalDate end) { this.start = start; this.end = end; }
    }

    /**
     * Can the vehicle be booked for [from, to)?  The vehicle's CURRENT status (Rented today, etc.) is deliberately
     * not an input: only the other bookings' dates, the maintenance windows and a manual out-of-service flag count.
     * @return null when free, otherwise a user-readable reason
     */
    public static String conflict(boolean manuallyOutOfService, List<BookedRange> bookings,
                                  List<MaintenanceWindow> maintenance, LocalDate from, LocalDate to) {
        if (manuallyOutOfService) return "This vehicle is currently out of service.";
        for (BookedRange b : bookings)
            if (bookingsOverlap(from, to, b.from, b.to))
                return "This vehicle is already reserved for some of these dates.";
        for (MaintenanceWindow m : maintenance)
            if (maintenanceBlocks(from, to, m.start, m.end))
                return "This vehicle is under maintenance from " + m.start +
                       (m.end == null ? " until further notice." : " to " + m.end + ".");
        return null;
    }
}
