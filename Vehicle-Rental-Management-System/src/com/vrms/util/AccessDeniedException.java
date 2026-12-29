package com.vrms.util;

/**
 * Thrown by the DAO layer when the logged-in user is not allowed to perform
 * an operation (wrong role, or trying to touch another customer's data).
 * Unchecked on purpose: the GUI already hides/blocks these actions, so this is
 * the last line of defence and is reported by the global handler in MainApp.
 */
public class AccessDeniedException extends RuntimeException {
    public AccessDeniedException(String message) {
        super(message);
    }
}
