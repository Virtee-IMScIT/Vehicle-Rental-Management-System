package com.vrms.util;

import java.util.HashMap;
import java.util.Map;

/**
 * Very small in-memory brute-force guard for the desktop login screen:
 * after MAX_FAILURES wrong attempts for a username, further attempts are
 * refused for LOCK_MILLIS. (It is per-process, which is fine for a desktop app.)
 */
public final class LoginThrottle {

    private static final int  MAX_FAILURES = 5;
    private static final long LOCK_MILLIS  = 60_000;

    private static final Map<String, int[]>  failures = new HashMap<>();
    private static final Map<String, Long>   lockedUntil = new HashMap<>();

    private LoginThrottle() {}

    /** @return seconds remaining if locked, 0 if the attempt may proceed. */
    public static synchronized long secondsLocked(String username) {
        Long until = lockedUntil.get(key(username));
        if (until == null) return 0;
        long left = until - System.currentTimeMillis();
        if (left <= 0) { lockedUntil.remove(key(username)); failures.remove(key(username)); return 0; }
        return (left + 999) / 1000;
    }

    public static synchronized void recordFailure(String username) {
        String k = key(username);
        int[] n = failures.computeIfAbsent(k, x -> new int[1]);
        if (++n[0] >= MAX_FAILURES) lockedUntil.put(k, System.currentTimeMillis() + LOCK_MILLIS);
    }

    public static synchronized void recordSuccess(String username) {
        failures.remove(key(username));
        lockedUntil.remove(key(username));
    }

    /** test hook */
    static synchronized void reset() { failures.clear(); lockedUntil.clear(); }

    private static String key(String u) { return u == null ? "" : u.trim().toLowerCase(); }
}
