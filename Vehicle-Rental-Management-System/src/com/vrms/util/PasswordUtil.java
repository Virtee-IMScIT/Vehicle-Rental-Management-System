package com.vrms.util;

import org.bouncycastle.crypto.generators.OpenBSDBCrypt;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * BCrypt password hashing (OpenBSD bcrypt, via the Bouncy Castle provider
 * jar in /lib). Hashes look like  $2y$10$<22-char salt><31-char hash>.
 * Plain-text passwords are never stored or logged.
 */
public final class PasswordUtil {

    public static final int COST = 10;            // 2^10 rounds
    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72;       // bcrypt input limit

    private static final SecureRandom RNG = new SecureRandom();
    /** Verified against when the user does not exist, so timing is similar. */
    private static final String DUMMY_HASH =
            hash("dummy-password-for-timing".toCharArray());

    private PasswordUtil() {}

    public static String hash(char[] password) {
        byte[] salt = new byte[16];
        RNG.nextBytes(salt);
        return OpenBSDBCrypt.generate(password, salt, COST);
    }

    public static boolean verify(char[] password, String storedHash) {
        if (password == null || storedHash == null) return false;
        try {
            return OpenBSDBCrypt.checkPassword(storedHash, password);
        } catch (IllegalArgumentException e) {
            return false;       // malformed hash or over-long password
        }
    }

    /** Burn roughly the same time as a real check (unknown-user case). */
    public static void verifyDummy(char[] password) {
        verify(password, DUMMY_HASH);
    }

    /** Policy check for NEW passwords. */
    public static void validateNewPassword(char[] pw) throws VRMSException {
        if (pw == null || pw.length < MIN_LENGTH)
            throw new VRMSException("Password must be at least " + MIN_LENGTH + " characters.");
        if (new String(pw).getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new VRMSException("Password is too long (max " + MAX_BYTES + " bytes).");
        boolean letter = false, digit = false;
        for (char c : pw) {
            if (Character.isLetter(c)) letter = true;
            if (Character.isDigit(c))  digit = true;
        }
        if (!letter || !digit)
            throw new VRMSException("Password must contain at least one letter and one digit.");
    }

    public static void wipe(char[] pw) {
        if (pw != null) Arrays.fill(pw, '\0');
    }
}
