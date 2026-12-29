package com.screentimedisplay.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;

public final class DisplayService extends Service {
    public static final String CHANNEL = "screen_time_display_v2";
    public static final String STOP = "io.github.maxihuang123.screenwidget.STOP";
    private static final int ID = 42;
    private HandlerThread thread;
    private Handler handler;
    private final Handler publisher = new Handler(android.os.Looper.getMainLooper());
    private boolean destroyed;
    private final Runnable update = new Runnable() {
        @Override public void run() {
            if (!DisplayPreferences.enabled(DisplayService.this) || !canNotify(DisplayService.this)) {
                stopSelf(); return;
            }
            UsageRepository.Snapshot snapshot = UsageRepository.read(DisplayService.this);
            publisher.post(() -> {
                if (!destroyed && DisplayPreferences.enabled(DisplayService.this)) {
                    ScreenTimeWidget.updateAll(DisplayService.this, snapshot);
                    getSystemService(NotificationManager.class).notify(ID, notification(snapshot));
                }
            });
            // No wake locks or exact alarms. Re-evaluate once a minute; screen transitions refresh immediately.
            PowerManager power = getSystemService(PowerManager.class);
            handler.postDelayed(this, power.isInteractive() ? 30000 : 60000);
        }
    };
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            handler.removeCallbacks(update);
            // Let UsageStats finish recording screen/lock transitions before the query.
            handler.postDelayed(update, 1200);
        }
    };
    public static boolean canNotify(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                && manager.areNotificationsEnabled() && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }
    public static void ensureChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel previous = manager.getNotificationChannel("screen_time_display");
        // A blocked old channel remains blocked; app-wide restrictions remain Android-owned.
        int importance = previous == null || previous.getImportance() == NotificationManager.IMPORTANCE_LOW
                ? NotificationManager.IMPORTANCE_DEFAULT : previous.getImportance();
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Screen time display", importance);
        channel.setDescription("Your screen time today, updated while you use your phone");
        // Leave lock-screen redaction under system control.
        channel.setShowBadge(false);
        channel.setSound(null, null);
        channel.enableVibration(false);
        manager.createNotificationChannel(channel);
    }
    public static void start(Context context) { context.startForegroundService(new Intent(context, DisplayService.class)); }
    @Override public void onCreate() {
        super.onCreate(); ensureChannel(this);
        thread = new HandlerThread("screen-time"); thread.start(); handler = new Handler(thread.getLooper());
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON); filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT); filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED); filter.addAction(Intent.ACTION_DATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(changes, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(changes, filter);
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if ((intent != null && STOP.equals(intent.getAction())) || !DisplayPreferences.enabled(this)) {
            DisplayPreferences.setEnabled(this, false); stopSelf(); return START_NOT_STICKY;
        }
        if (!UsageRepository.hasAccess(this) || !canNotify(this)) { stopSelf(); return START_NOT_STICKY; }
        Notification initial = notification(null);
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(ID, initial);
        handler.removeCallbacks(update); handler.post(update);
        return START_STICKY;
    }
    private Notification notification(UsageRepository.Snapshot snapshot) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, DisplayService.class).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String title = snapshot == null ? "Updating screen time…" : snapshot.available ? UsageRepository.format(snapshot.total) + " today" : "Screen time unavailable";
        String detail = snapshot == null ? "Screen Time Widget" : !snapshot.available ? snapshot.message : DisplayPreferences.showApps(this) ? snapshot.topApps(3) : "Unlocked screen time · Tap for app breakdown";
        // A safe public fallback for phones configured to redact notification contents.
        // App names stay out of the fallback even when they are enabled in the full display.
        Notification.Builder publicBuilder = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_screen_time).setContentTitle(title)
                .setContentText("Unlocked screen time today").setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setShowWhen(false)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomBigContentView(DisplayViews.notification(this, snapshot, true, false));
        if (getResources().getConfiguration().fontScale <= 1.3f && snapshot != null && snapshot.available)
            publicBuilder.setCustomContentView(DisplayViews.notification(this, snapshot, false, false));
        Notification.Builder builder = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_screen_time)
                .setContentTitle(title).setContentText(detail).setColor(getColor(R.color.primary))
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomBigContentView(DisplayViews.notification(this, snapshot, true, DisplayPreferences.showApps(this)))
                .setContentIntent(open).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(publicBuilder.build())
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .addAction(new Notification.Action.Builder(null, "Pause display", stop).build());
        // Native collapsed text handles very large fonts within Android's 48dp allowance.
        if (getResources().getConfiguration().fontScale <= 1.3f && snapshot != null && snapshot.available)
            builder.setCustomContentView(DisplayViews.notification(this, snapshot, false, false));
        return builder.build();
    }
    @Override public void onDestroy() {
        destroyed = true; publisher.removeCallbacksAndMessages(null);
        handler.removeCallbacksAndMessages(null); unregisterReceiver(changes); thread.quitSafely();
        stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
