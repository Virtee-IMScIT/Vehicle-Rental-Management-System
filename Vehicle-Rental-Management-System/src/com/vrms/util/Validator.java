package com.vrms.util;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/** Central input validation shared by the GUI and the DAO layer. */
public final class Validator {

    private static final Pattern EMAIL    = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE    = Pattern.compile("^\\d{10}$");
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_.-]{3,30}$");
    private static final Pattern LICENSE  = Pattern.compile("^[A-Za-z0-9 /-]{5,30}$");
    private static final Pattern VEH_ID   = Pattern.compile("^[A-Za-z0-9_-]{2,20}$");

    private Validator() {}

    public static void notEmpty(String v, String field) throws VRMSException {
        if (v == null || v.trim().isEmpty())
            throw new VRMSException(field + " cannot be empty.");
    }

    public static void maxLen(String v, int max, String field) throws VRMSException {
        if (v != null && v.length() > max)
            throw new VRMSException(field + " is too long (max " + max + " characters).");
    }

    public static void email(String v) throws VRMSException {
        notEmpty(v, "Email");
        maxLen(v, 100, "Email");
        if (!EMAIL.matcher(v.trim()).matches())
            throw new VRMSException("Please enter a valid email address.");
    }

    public static void phone(String v) throws VRMSException {
        if (v == null || !PHONE.matcher(v.trim()).matches())
            throw new VRMSException("Phone number must be exactly 10 digits.");
    }

    public static void username(String v) throws VRMSException {
        if (v == null || !USERNAME.matcher(v.trim()).matches())
            throw new VRMSException("Username must be 3-30 characters: letters, digits, '.', '_' or '-'.");
    }

    public static void licenseNo(String v) throws VRMSException {
        if (v == null || !LICENSE.matcher(v.trim()).matches())
            throw new VRMSException("Driving licence no. must be 5-30 characters (letters, digits, space, '-' or '/').");
    }

    public static void vehicleId(String v) throws VRMSException {
        if (v == null || !VEH_ID.matcher(v.trim()).matches())
            throw new VRMSException("Vehicle ID must be 2-20 characters: letters, digits, '-' or '_'.");
    }

    public static void fullName(String v) throws VRMSException {
        notEmpty(v, "Full name");
        maxLen(v, 100, "Full name");
    }

    public static LocalDate date(String v, String field) throws VRMSException {
        if (v == null || v.trim().isEmpty())
            throw new VRMSException(field + " is required (format YYYY-MM-DD).");
        try {
            return LocalDate.parse(v.trim());
        } catch (DateTimeParseException e) {
            throw new VRMSException(field + " must be a valid date in YYYY-MM-DD format.");
        }
    }

    public static double positiveAmount(double v, String field) throws VRMSException {
        if (Double.isNaN(v) || Double.isInfinite(v) || v <= 0)
            throw new VRMSException(field + " must be greater than 0.");
        if (v > 10_000_000) throw new VRMSException(field + " is unrealistically large.");
        return Math.round(v * 100.0) / 100.0;
    }

    public static double nonNegativeAmount(double v, String field) throws VRMSException {
        if (Double.isNaN(v) || Double.isInfinite(v) || v < 0)
            throw new VRMSException(field + " cannot be negative.");
        if (v > 10_000_000) throw new VRMSException(field + " is unrealistically large.");
        return Math.round(v * 100.0) / 100.0;
    }

    /** Parses a money string safely (no exponent notation, max 2 decimals). */
    public static double parseAmount(String s, String field) throws VRMSException {
        if (s == null || !s.trim().matches("^\\d{1,8}(\\.\\d{1,2})?$"))
            throw new VRMSException(field + " must be a number such as 1500 or 1500.50.");
        return Double.parseDouble(s.trim());
    }

    public static void oneOf(String v, String field, String... allowed) throws VRMSException {
        for (String a : allowed) if (a.equals(v)) return;
        throw new VRMSException(field + " has an invalid value: " + v);
    }
}
