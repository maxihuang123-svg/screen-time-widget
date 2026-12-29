package com.screentimedisplay.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import java.text.DateFormat;
import java.util.Date;

/** Shared by the launcher, system notification and native in-app previews. */
public final class DisplayViews {
    private static final int[] WROWS = {R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3};
    private static final int[] WICONS = {R.id.widget_icon_1, R.id.widget_icon_2, R.id.widget_icon_3};
    private static final int[] WNAMES = {R.id.widget_name_1, R.id.widget_name_2, R.id.widget_name_3};
    private static final int[] WTIMES = {R.id.widget_time_1, R.id.widget_time_2, R.id.widget_time_3};
    private static final int[] WBARS = {R.id.widget_bar_1, R.id.widget_bar_2, R.id.widget_bar_3};
    private static final int[] NROWS = {R.id.notification_row_1, R.id.notification_row_2, R.id.notification_row_3};
    private static final int[] NICONS = {R.id.notification_icon_1, R.id.notification_icon_2, R.id.notification_icon_3};
    private static final int[] NNAMES = {R.id.notification_name_1, R.id.notification_name_2, R.id.notification_name_3};
    private static final int[] NTIMES = {R.id.notification_time_1, R.id.notification_time_2, R.id.notification_time_3};
    private static final LruCache<String, Bitmap> icons = new LruCache<>(48);
    private DisplayViews() {}

    public static RemoteViews widget(Context context, UsageRepository.Snapshot snapshot, int width, int height) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_screen_time);
        float scale = context.getResources().getConfiguration().fontScale;
        boolean compact = width < 240 || height < 160 || scale > 1.2f;
        int padding = compact ? 12 : 16;
        int totalSize = compact ? 28 : 36;
        int baseHeight = (int) Math.ceil(padding * 2 + 14 + (18 + totalSize * 1.15f + 14) * scale);
        int rowHeight = (int) Math.ceil(Math.max(24, 18 * scale + 6) + 6);
        int count = Math.min(3, Math.max(0, (height - baseHeight - 8) / rowHeight));
        views.setViewPadding(R.id.widget_root, dp(context, padding), dp(context, padding), dp(context, padding), dp(context, padding));
        views.setTextViewTextSize(R.id.widget_total, TypedValue.COMPLEX_UNIT_SP, totalSize);
        views.setTextViewText(R.id.widget_total, snapshot.available ? UsageRepository.compactFormat(snapshot.total) : "Set up");
        views.setContentDescription(R.id.widget_total, snapshot.available
                ? "Unlocked screen time today: " + UsageRepository.format(snapshot.total) : snapshot.message);
        views.setViewVisibility(R.id.widget_today, width < 220 || scale > 1.3f ? View.GONE : View.VISIBLE);
        // Prioritize the total at the smallest size with very large text.
        views.setViewVisibility(R.id.widget_footer, height >= baseHeight - 8 ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_header, height >= padding * 2 + (18 + totalSize * 1.15f) * scale ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_apps, count > 0 ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_empty, count > 0 && (!snapshot.available || snapshot.apps.isEmpty()) ? View.VISIBLE : View.GONE);
        views.setTextViewText(R.id.widget_empty, snapshot.available ? "No app activity yet" : snapshot.message);
        for (int i = 0; i < 3; i++) {
            boolean visible = snapshot.available && i < Math.min(count, snapshot.apps.size());
            views.setViewVisibility(WROWS[i], visible ? View.VISIBLE : View.GONE);
            if (!visible) continue;
            UsageRepository.AppTime app = snapshot.apps.get(i);
            views.setTextViewText(WNAMES[i], app.label);
            views.setTextViewText(WTIMES[i], UsageRepository.compactFormat(app.millis));
            views.setContentDescription(WROWS[i], app.label + ", " + UsageRepository.format(app.millis));
            views.setProgressBar(WBARS[i], 1000, (int) Math.min(1000, app.millis * 1000 / Math.max(1, snapshot.total)), false);
            setIcon(context, views, WICONS[i], app.packageName);
        }
        views.setTextViewText(R.id.widget_status, snapshot.available ? "Updated " + time(snapshot) : "Tap to set up");
        views.setContentDescription(R.id.widget_root, "Screen time today. " + (snapshot.available
                ? UsageRepository.format(snapshot.total) + ". Updated " + time(snapshot) + ". Tap for all apps." : snapshot.message + ". Tap to set up."));
        return views;
    }

    public static RemoteViews notification(Context context, UsageRepository.Snapshot snapshot, boolean expanded, boolean showApps) {
        RemoteViews views = new RemoteViews(context.getPackageName(), expanded
                ? R.layout.notification_screen_time_expanded : R.layout.notification_screen_time);
        String total = snapshot == null ? "Updating…" : snapshot.available
                ? UsageRepository.compactFormat(snapshot.total) : "Unavailable";
        views.setTextViewText(R.id.notification_total, total);
        views.setContentDescription(R.id.notification_total, snapshot != null && snapshot.available
                ? UsageRepository.format(snapshot.total) + " unlocked screen time today" : total);
        if (!expanded) return views;
        int count = snapshot != null && snapshot.available && showApps ? Math.min(3, snapshot.apps.size()) : 0;
        if (context.getResources().getConfiguration().fontScale > 1.3f) count = Math.min(2, count);
        views.setViewVisibility(R.id.notification_apps, count > 0 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 3; i++) {
            views.setViewVisibility(NROWS[i], i < count ? View.VISIBLE : View.GONE);
            if (i >= count) continue;
            UsageRepository.AppTime app = snapshot.apps.get(i);
            views.setTextViewText(NNAMES[i], app.label);
            views.setTextViewText(NTIMES[i], UsageRepository.compactFormat(app.millis));
            views.setContentDescription(NROWS[i], app.label + ", " + UsageRepository.format(app.millis));
            setIcon(context, views, NICONS[i], app.packageName);
        }
        views.setTextViewText(R.id.notification_status, snapshot == null ? "Reading Android’s usage records"
                : !snapshot.available ? snapshot.message : "Updated " + time(snapshot) + " · Tap for all apps");
        return views;
    }

    private static void setIcon(Context context, RemoteViews views, int id, String packageName) {
        if (packageName.startsWith("sample:")) {
            int icon = packageName.equals("sample:reader") ? R.drawable.sample_reader
                    : packageName.equals("sample:maps") ? R.drawable.sample_maps : R.drawable.sample_messages;
            views.setImageViewResource(id, icon);
            return;
        }
        int size = dp(context, 32);
        String key = packageName + ":" + size;
        Bitmap bitmap = icons.get(key);
        if (bitmap == null) {
            try {
                Drawable drawable = context.getPackageManager().getApplicationIcon(packageName);
                bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                drawable.setBounds(0, 0, size, size); drawable.draw(new Canvas(bitmap));
                icons.put(key, bitmap);
            } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException ignored) {
                views.setImageViewResource(id, R.drawable.ic_app_placeholder); return;
            }
        }
        views.setImageViewBitmap(id, bitmap);
    }
    private static String time(UsageRepository.Snapshot snapshot) {
        return DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(snapshot.updated));
    }
    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
