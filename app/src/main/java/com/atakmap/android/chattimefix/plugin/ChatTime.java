package com.atakmap.android.chattimefix.plugin;

/**
 * Time rules that mirror how ATAK orders a conversation.
 *
 * <p>ChatDatabase.getHistory sorts with {@code ORDER BY CASE WHEN receiveTime IS NULL THEN sentTime
 * ELSE receiveTime END DESC}. A row whose effective time is in the future therefore stays the
 * newest line of its conversation until the clock catches up.
 */
public final class ChatTime {

    /** Allowed clock drift before a message counts as "in the future". */
    public static final long DEFAULT_TOLERANCE_MS = 5 * 60 * 1000L;

    private ChatTime() {}

    /** Reads a bundle value that may be stored as a number or a numeric string. */
    public static Long toMillis(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String) {
            try {
                return Long.parseLong(((String) value).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** The time ATAK sorts by: receiveTime, or sentTime when receiveTime is missing. */
    public static Long effectiveTime(Long receiveTime, Long sentTime) {
        return receiveTime != null ? receiveTime : sentTime;
    }

    /** True when the time is later than now plus the tolerance. */
    public static boolean isFuture(Long time, long nowMs, long toleranceMs) {
        return time != null && time > nowMs + toleranceMs;
    }
}
