package com.vrms.util;

import com.vrms.model.User;
import java.security.SecureRandom;

public class SessionManager {

    private static User currentUser = null;

    // ── Auth ────────────────────────────────────────────────
    public static void login(User user)  { currentUser = user; }
    public static void logout()          { currentUser = null; }
    public static User getCurrentUser()  { return currentUser; }
    public static boolean isLoggedIn()   { return currentUser != null; }

    // ── Role checks ──────────────────────────────────────────
    public static boolean isAdmin()    { return currentUser != null && "ADMIN".equals(currentUser.getRole()); }
    public static boolean isStaff()    { return currentUser != null && "STAFF".equals(currentUser.getRole()); }
    public static boolean isCustomer() { return currentUser != null && "CUSTOMER".equals(currentUser.getRole()); }

    /**
     * ROLE-BASED ACCESS GUARD — call at top of any restricted screen.
     * Shows a clear error and throws VRMSException if the role is not allowed.
     *
     * Example usage:
     *   SessionManager.requireRole("ADMIN");          // only admins
     *   SessionManager.requireRole("ADMIN","STAFF");  // admins and staff
     */
    public static void requireRole(String... allowedRoles) throws VRMSException {
        if (!isLoggedIn())
            throw new VRMSException("⚠ You are not logged in. Please login first.");
        String role = currentUser.getRole();
        for (String r : allowedRoles) {
            if (r.equalsIgnoreCase(role)) return; // ✅ allowed
        }
        throw new VRMSException(
            "🚫 Access Denied!\n\n" +
            "Your role  : " + role + "\n" +
            "Required   : " + String.join(" or ", allowedRoles) + "\n\n" +
            "Please contact your administrator."
        );
    }

    /**
     * Silent role check — returns true/false without throwing.
     * Use for hiding/showing UI elements.
     */
    public static boolean hasRole(String... allowedRoles) {
        if (!isLoggedIn()) return false;
        String role = currentUser.getRole();
        for (String r : allowedRoles)
            if (r.equalsIgnoreCase(role)) return true;
        return false;
    }

    // ── Input validators (delegate to Validator; kept for existing callers) ──
    public static void validateDays(int days) throws VRMSException {
        if (days <= 0)   throw new VRMSException("Number of days must be greater than 0. You entered: " + days);
        if (days > 365)  throw new VRMSException("Rental cannot exceed 365 days. You entered: " + days);
    }
    public static void validatePhone(String phone)           throws VRMSException { Validator.phone(phone); }
    public static void validateEmail(String email)           throws VRMSException { Validator.email(email); }
    public static void validateNotEmpty(String v, String f)  throws VRMSException { Validator.notEmpty(v, f); }
    public static void validateRentPerDay(double rent)       throws VRMSException { Validator.positiveAmount(rent, "Rent per day"); }
    public static void validateAmount(double a, String f)    throws VRMSException { Validator.nonNegativeAmount(a, f); }

    // ── Guards used by the DAO layer ─────────────────────────
    /** Id of the logged-in user, or AccessDeniedException if nobody is logged in. */
    public static int requireUserId() {
        if (currentUser == null) throw new AccessDeniedException("You are not logged in.");
        return currentUser.getId();
    }

    /** Unchecked variant of requireRole for DAO code. */
    public static void requireRoleOrDeny(String... allowedRoles) {
        try { requireRole(allowedRoles); }
        catch (VRMSException e) { throw new AccessDeniedException(e.getMessage()); }
    }

    // ── Captcha ──────────────────────────────────────────────
    public static String generateCaptcha() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        SecureRandom rnd = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) sb.append(chars.charAt(rnd.nextInt(chars.length())));
        return sb.toString();
    }
}
