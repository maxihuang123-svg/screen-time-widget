package com.screentimedisplay.app;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import static org.junit.Assert.*;
import static com.screentimedisplay.app.UsageCalculator.*;

public class UsageCalculatorTest {
    private Event event(long time, int type, String app) { return new Event(time, type, app); }
    private Result calc(long start, long end, Event... events) { return calculate(Arrays.asList(events), start, end); }
    @Test public void appSwitchDoesNotDoubleCount() {
        Result result = calc(0, 100, event(10, UNLOCKED, null), event(10, RESUMED, "a"), event(40, RESUMED, "b"), event(41, PAUSED, "a"), event(90, SCREEN_OFF, null));
        assertEquals(80, result.total); assertEquals(Long.valueOf(30), result.apps.get("a")); assertEquals(Long.valueOf(50), result.apps.get("b"));
    }
    @Test public void lockScreenAndAmbientDisplayAreExcluded() {
        Result result = calc(0, 100, event(5, SCREEN_ON, null), event(10, RESUMED, "lock"), event(30, UNLOCKED, null), event(30, RESUMED, "a"), event(60, LOCKED, null), event(80, SCREEN_OFF, null));
        assertEquals(30, result.total); assertFalse(result.apps.containsKey("lock"));
    }
    @Test public void resumeAfterScreenOffCannotRestartCounting() {
        Result result = calc(0, 100, event(10, UNLOCKED, null), event(10, RESUMED, "a"), event(40, SCREEN_OFF, null), event(45, RESUMED, "a"));
        assertEquals(30, result.total);
    }
    @Test public void carrySessionAcrossMidnight() {
        Result result = calc(50, 100, event(20, UNLOCKED, null), event(30, RESUMED, "a"), event(80, SCREEN_OFF, null));
        assertEquals(30, result.total); assertEquals(Long.valueOf(30), result.apps.get("a"));
    }
    @Test public void currentSessionIsIncluded() {
        Result result = calc(0, 100, event(40, UNLOCKED, null), event(50, RESUMED, "a"));
        assertEquals(60, result.total); assertEquals(Long.valueOf(50), result.apps.get("a"));
    }
    @Test public void systemScreensCanMakeTotalLargerThanApps() {
        Result result = calc(0, 100, event(10, UNLOCKED, null), event(20, RESUMED, "a"), event(40, PAUSED, "a"), event(80, SCREEN_OFF, null));
        assertEquals(70, result.total); assertEquals(Long.valueOf(20), result.apps.get("a"));
    }
    @Test public void rebootClosesSession() {
        Result result = calc(0, 100, event(10, UNLOCKED, null), event(20, RESUMED, "a"), event(40, SHUTDOWN, null), event(60, STARTUP, null));
        assertEquals(30, result.total);
    }
    @Test public void unknownInitialStateIsNotInvented() {
        assertEquals(0, calculate(Collections.emptyList(), 0, 100).total);
    }
    @Test public void fallbackForMissingOemScreenEvents() {
        Result result = calc(0, 100, event(20, RESUMED, "a"), event(70, PAUSED, "a"));
        assertEquals(Long.valueOf(50), result.apps.get("a"));
        assertEquals(50, result.total);
    }
    @Test public void repeatedResumesDoNotInflateTotals() {
        Result result = calc(0, 100, event(10, UNLOCKED, null), event(10, RESUMED, "a"), event(30, RESUMED, "a"), event(60, PAUSED, "a"));
        assertEquals(Long.valueOf(50), result.apps.get("a"));
    }
    @Test public void pauseOfOlderActivityDoesNotClearNewActivityInSameApp() {
        Result result = calc(0, 100, event(10, UNLOCKED, null),
                new Event(10, RESUMED, "a", "FirstActivity"),
                new Event(30, RESUMED, "a", "SecondActivity"),
                new Event(35, PAUSED, "a", "FirstActivity"),
                new Event(80, PAUSED, "a", "SecondActivity"));
        assertEquals(Long.valueOf(70), result.apps.get("a"));
    }
    @Test public void outOfOrderInputIsSorted() {
        assertEquals(50, calc(0, 100, event(70, SCREEN_OFF, null), event(20, UNLOCKED, null)).total);
    }
    @Test public void ignoresFutureEvents() {
        assertEquals(80, calc(0, 100, event(20, UNLOCKED, null), event(120, SCREEN_OFF, null)).total);
    }
    @Test public void invalidTimeRangeReturnsZero() {
        assertEquals(0, calc(100, 50, event(0, UNLOCKED, null)).total);
    }
    @Test public void zeroAndSubMinuteFormattingAreHonest() {
        assertEquals("0 min", UsageRepository.format(0)); assertEquals("<1 min", UsageRepository.format(1000)); assertEquals("1 h 05 min", UsageRepository.format(3900000));
        assertEquals("1h 05m", UsageRepository.compactFormat(3900000));
    }
    @Test public void localMidnightHandlesDaylightSaving() {
        ZoneId berlin = ZoneId.of("Europe/Berlin");
        long now = ZonedDateTime.of(2026, 3, 29, 12, 0, 0, 0, berlin).toInstant().toEpochMilli();
        long start = UsageRepository.midnight(now, berlin);
        assertEquals(11 * 3600000L, now - start);
        long autumn = ZonedDateTime.of(2026, 10, 25, 12, 0, 0, 0, berlin).toInstant().toEpochMilli();
        assertEquals(13 * 3600000L, autumn - UsageRepository.midnight(autumn, berlin));
    }
}
