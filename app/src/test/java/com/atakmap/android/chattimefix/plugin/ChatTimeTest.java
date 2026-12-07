package com.atakmap.android.chattimefix.plugin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ChatTimeTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final long TOL = ChatTime.DEFAULT_TOLERANCE_MS;

    @Test
    public void receiveTimeWinsOverSentTime() {
        assertEquals(Long.valueOf(5L), ChatTime.effectiveTime(5L, 9L));
    }

    @Test
    public void sentTimeUsedWhenReceiveTimeMissing() {
        assertEquals(Long.valueOf(9L), ChatTime.effectiveTime(null, 9L));
    }

    @Test
    public void futureBeyondToleranceIsFlagged() {
        assertTrue(ChatTime.isFuture(NOW + TOL + 1, NOW, TOL));
    }

    @Test
    public void smallDriftAndPastAreNotFlagged() {
        assertFalse(ChatTime.isFuture(NOW + TOL, NOW, TOL));
        assertFalse(ChatTime.isFuture(NOW - 1000, NOW, TOL));
        assertFalse(ChatTime.isFuture(null, NOW, TOL));
    }

    @Test
    public void toMillisAcceptsNumbersAndNumericStrings() {
        assertEquals(Long.valueOf(42L), ChatTime.toMillis(42));
        assertEquals(Long.valueOf(42L), ChatTime.toMillis(" 42 "));
        assertNull(ChatTime.toMillis("abc"));
        assertNull(ChatTime.toMillis(null));
    }
}
