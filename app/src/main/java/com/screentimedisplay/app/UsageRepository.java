package com.screentimedisplay.app;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Process;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class UsageRepository {
    public static final class AppTime {
        public final String label, packageName;
        public final long millis;
        AppTime(String label, String packageName, long millis) {
            this.label = label; this.packageName = packageName; this.millis = millis;
        }
    }
    public static final class Snapshot {
        public final boolean available;
        public final String message;
        public final long total, updated;
        public final List<AppTime> apps;
        Snapshot(boolean available, String message, long total, long updated, List<AppTime> apps) {
            this.available = available; this.message = message; this.total = total;
            this.updated = updated; this.apps = apps;
        }
        public String topApps(int count) {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < Math.min(count, apps.size()); i++) {
                if (i > 0) out.append('\n');
                out.append(apps.get(i).label).append(" · ").append(format(apps.get(i).millis));
            }
            return out.length() == 0 ? "No app activity recorded today" : out.toString();
        }
    }
    private UsageRepository() {}
    public static boolean hasAccess(Context context) {
        AppOpsManager ops = context.getSystemService(AppOpsManager.class);
        return ops != null && ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), context.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }
    public static long midnight(long now, ZoneId zone) {
        return Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli();
    }
    public static Snapshot read(Context context) {
        long now = System.currentTimeMillis();
        if (!hasAccess(context)) return unavailable("Allow usage access to see your time", now);
        try {
            long start = midnight(now, ZoneId.systemDefault());
            UsageStatsManager manager = context.getSystemService(UsageStatsManager.class);
            // Look back two days to reconstruct sessions that span midnight, without daily-bucket rounding.
            UsageEvents events = manager == null ? null : manager.queryEvents(start - 172800000L, now);
            if (events == null) return unavailable("Unlock your phone, then refresh", now);
            List<UsageCalculator.Event> timeline = new ArrayList<>();
            UsageEvents.Event event = new UsageEvents.Event();
            while (events.hasNextEvent()) {
                events.getNextEvent(event);
                int type = event.getEventType();
                if (type == 1 || type == 2 || (type >= 15 && type <= 18) || type == 26 || type == 27)
                    timeline.add(new UsageCalculator.Event(event.getTimeStamp(), type, event.getPackageName(), event.getClassName()));
            }
            UsageCalculator.Result result = UsageCalculator.calculate(timeline, start, now);
            List<AppTime> apps = new ArrayList<>();
            result.apps.entrySet().stream().filter(item -> item.getValue() > 0)
                    .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                    .forEach(item -> apps.add(new AppTime(label(context, item.getKey()), item.getKey(), item.getValue())));
            return new Snapshot(true, "", result.total, now, apps);
        } catch (RuntimeException error) {
            return unavailable("Couldn’t read usage. Check usage access and refresh.", now);
        }
    }
    private static Snapshot unavailable(String message, long now) {
        return new Snapshot(false, message, 0, now, new ArrayList<>());
    }
    private static String label(Context context, String pkg) {
        try { return context.getPackageManager().getApplicationLabel(
                context.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (PackageManager.NameNotFoundException | RuntimeException ignored) { return pkg; }
    }
    public static String format(long millis) {
        if (millis > 0 && millis < 60000) return "<1 min";
        long minutes = Math.max(0, millis) / 60000;
        return minutes < 60 ? minutes + " min" : String.format(Locale.getDefault(), "%d h %02d min", minutes / 60, minutes % 60);
    }
    public static String compactFormat(long millis) {
        if (millis > 0 && millis < 60000) return "<1m";
        long minutes = Math.max(0, millis) / 60000;
        return minutes < 60 ? minutes + "m" : String.format(Locale.getDefault(), "%dh %02dm", minutes / 60, minutes % 60);
    }
}
