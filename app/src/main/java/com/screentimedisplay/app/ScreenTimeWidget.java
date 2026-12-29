package com.screentimedisplay.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.RemoteViews;
import android.os.Build;
import android.util.SizeF;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ScreenTimeWidget extends AppWidgetProvider {
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        android.content.BroadcastReceiver.PendingResult pending = goAsync();
        worker.execute(() -> { try { updateAll(context, UsageRepository.read(context)); } finally { pending.finish(); } });
    }
    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        onUpdate(context, manager, new int[]{id});
    }
    public static void updateAll(Context context, UsageRepository.Snapshot snapshot) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, ScreenTimeWidget.class));
        for (int id : ids) {
            Bundle options = manager.getAppWidgetOptions(id);
            RemoteViews view;
            if (Build.VERSION.SDK_INT >= 31) {
                Map<SizeF, RemoteViews> sizes = new LinkedHashMap<>();
                sizes.put(new SizeF(180, 120), clickable(context, snapshot, 180, 120));
                sizes.put(new SizeF(240, 160), clickable(context, snapshot, 240, 160));
                sizes.put(new SizeF(240, 190), clickable(context, snapshot, 240, 190));
                sizes.put(new SizeF(240, 220), clickable(context, snapshot, 240, 220));
                sizes.put(new SizeF(240, 280), clickable(context, snapshot, 240, 280));
                view = new RemoteViews(sizes);
            } else {
                view = clickable(context, snapshot, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 240),
                        options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 220));
            }
            manager.updateAppWidget(id, view);
        }
    }
    private static RemoteViews clickable(Context context, UsageRepository.Snapshot snapshot, int width, int height) {
        RemoteViews view = DisplayViews.widget(context, snapshot, width, height);
        view.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return view;
    }
}
