package com.screentimedisplay.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Deterministic timeline reducer. One foreground app is counted at a time. */
public final class UsageCalculator {
    public static final int RESUMED = 1, PAUSED = 2, SCREEN_ON = 15, SCREEN_OFF = 16,
            LOCKED = 17, UNLOCKED = 18, SHUTDOWN = 26, STARTUP = 27;
    public static final class Event {
        public final long time;
        public final int type;
        public final String app;
        public final String activity;
        public Event(long time, int type, String app) { this(time, type, app, null); }
        public Event(long time, int type, String app, String activity) { this.time = time; this.type = type; this.app = app; this.activity = activity; }
    }
    public static final class Result {
        public final long total;
        public final Map<String, Long> apps;
        Result(long total, Map<String, Long> apps) { this.total = total; this.apps = Collections.unmodifiableMap(apps); }
    }
    private UsageCalculator() {}

    public static Result calculate(List<Event> events, long start, long end) {
        if (end <= start) return new Result(0, new LinkedHashMap<>());
        // queryEvents returns chronological events; stable sorting also protects import/test callers.
        List<Event> sorted = new ArrayList<>(events);
        sorted.sort((a, b) -> Long.compare(a.time, b.time));
        boolean interactive = false, unlocked = false, visibilityKnown = false;
        String foreground = null, foregroundActivity = null;
        long cursor = start, total = 0;
        Map<String, Long> apps = new LinkedHashMap<>();
        for (Event event : sorted) {
            if (event.time > end) break;
            long at = Math.max(start, event.time);
            if (at > cursor && interactive && unlocked) {
                long duration = at - cursor;
                total += duration;
                if (foreground != null) apps.merge(foreground, duration, Long::sum);
            }
            cursor = Math.max(cursor, at);
            switch (event.type) {
                case SCREEN_ON: visibilityKnown = true; interactive = true; break;
                case SCREEN_OFF:
                case SHUTDOWN:
                case STARTUP: visibilityKnown = true; interactive = false; unlocked = false; foreground = null; foregroundActivity = null; break;
                case LOCKED: visibilityKnown = true; unlocked = false; foreground = null; foregroundActivity = null; break;
                case UNLOCKED: visibilityKnown = true; interactive = true; unlocked = true; break;
                case RESUMED:
                    // Resume is also useful on OEMs that omit initial screen/keyguard events.
                    if (event.app != null && !event.app.isEmpty()) {
                        foreground = event.app;
                        foregroundActivity = event.activity;
                        if (!visibilityKnown) { interactive = true; unlocked = true; }
                    }
                    break;
                case PAUSED:
                    if (event.app != null && event.app.equals(foreground)
                            && java.util.Objects.equals(event.activity, foregroundActivity)) {
                        foreground = null; foregroundActivity = null;
                        // Without screen/keyguard evidence, only the observed app session is known.
                        if (!visibilityKnown) { interactive = false; unlocked = false; }
                    }
                    break;
                default: break;
            }
        }
        if (end > cursor && interactive && unlocked) {
            long duration = end - cursor;
            total += duration;
            if (foreground != null) apps.merge(foreground, duration, Long::sum);
        }
        return new Result(total, apps);
    }
}
