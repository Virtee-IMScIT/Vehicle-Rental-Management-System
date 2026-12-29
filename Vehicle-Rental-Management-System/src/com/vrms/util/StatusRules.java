package com.vrms.util;

/**
 * Pure state rules for maintenance jobs and the vehicle's physical status (unit-tested, no database).
 */
public final class StatusRules {

    private StatusRules() {}

    /** Maintenance job flow: Scheduled -> In Progress -> Completed. Nothing else is allowed. */
    public static boolean canTransition(String from, String to) {
        if ("Scheduled".equals(from))   return "In Progress".equals(to);
        if ("In Progress".equals(from)) return "Completed".equals(to);
        return false;                    // Completed is final; unknown states are refused
    }

    /**
     * The vehicle's physical status after a change.
     *  - a job In Progress                      -> Maintenance
     *  - a picked-up, not yet returned booking  -> Rented
     *  - otherwise a Rented vehicle becomes Available again; a Maintenance vehicle becomes Available only when
     *    a maintenance job has just been finished/removed ({@code releaseMaintenance}), so a vehicle an admin
     *    took out of service by hand is never released by an unrelated booking event.
     */
    public static String vehicleStatus(String current, boolean jobInProgress, boolean pickedUpBooking,
                                       boolean releaseMaintenance) {
        if (jobInProgress)   return "Maintenance";
        if (pickedUpBooking) return "Rented";
        if ("Rented".equals(current)) return "Available";
        if ("Maintenance".equals(current) && releaseMaintenance) return "Available";
        return current;
    }
}
