package com.screentimedisplay.app;

import android.Manifest;
import android.app.NotificationManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;
import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends AppCompatActivity {
    private final Handler main = new Handler();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout content, appRows;
    private TextView total, updated, empty;
    private MaterialButton displayButton;
    private MaterialButton appsButton;
    private boolean showAllApps;
    private boolean resumed = false, reading = false;
    private int renderVersion = 0;
    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); if (resumed) main.postDelayed(this, 30000); }
    };
    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        boolean light = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(light);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightNavigationBars(light);
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(getColor(R.color.surface));
        DisplayService.ensureChannel(this);
    }
    @Override protected void onResume() {
        super.onResume(); resumed = true; render(); main.removeCallbacks(tick); main.post(tick);
        if (DisplayPreferences.enabled(this) && UsageRepository.hasAccess(this) && DisplayService.canNotify(this)) {
            try { DisplayService.start(this); } catch (RuntimeException e) { feedback("Display couldn’t start. Try Show on lock screen again."); }
        }
    }
    @Override protected void onPause() { resumed = false; main.removeCallbacks(tick); super.onPause(); }
    @Override protected void onDestroy() { worker.shutdownNow(); main.removeCallbacksAndMessages(null); super.onDestroy(); }
    private void render() {
        renderVersion++;
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(16), dp(24), dp(24));
        scroll.addView(content); setContentView(scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        ViewCompat.requestApplyInsets(scroll);
        TextView title = text("Screen time", 28, true, false); add(title, 0, 8);
        add(text("See your day at a glance.", 16, false, true), 0, 24);
        boolean access = UsageRepository.hasAccess(this);
        if (!access) {
            add(button("Preview with sample data", () -> startActivity(
                    new Intent(this, DisplayPreviewActivity.class).putExtra("sample", true))), 0, 24);
            add(text("Allow usage access", 20, true, false), 0, 4);
            add(text("Android needs your permission to read screen time and app usage. Your data stays on this phone.", 16, false, true), 0, 8);
            add(button("Open usage access", () -> open(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).setData(Uri.parse("package:" + getPackageName())))), 0, 24);
        }
        add(text("Today", 20, true, false), 0, 4);
        total = text(access ? "Updating…" : "Usage access needed", access ? 36 : 20, true, false);
        total.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); add(total, 0, 4);
        updated = text(access ? "Reading Android’s usage records" : "Enable usage access above to see your total.", 14, false, true);
        add(updated, 0, 16);
        add(text("By app", 20, true, false), 0, 8);
        empty = text(access ? "Updating app usage…" : "Your app breakdown will appear here.", 16, false, true); add(empty, 0, 8);
        appRows = new LinearLayout(this); appRows.setOrientation(LinearLayout.VERTICAL); add(appRows, 0, 8);
        appsButton = button("Show all apps", () -> { showAllApps = !showAllApps; refresh(); });
        appsButton.setVisibility(View.GONE); add(appsButton, 0, 8);
        add(button("Refresh", this::refresh), 0, 28);
        add(text("Lock screen", 20, true, false), 0, 4);
        add(text("Shows today’s total as an ongoing notification. Android controls its size and placement.", 16, false, true), 0, 8);
        boolean notify = DisplayService.canNotify(this);
        if (!notify) {
            add(button("Allow notifications", () -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 10);
                else notificationSettings();
            }), 0, 8);
        }
        displayButton = button(DisplayPreferences.enabled(this) ? "Pause lock-screen display" : "Show on lock screen", () -> {
            if (DisplayPreferences.enabled(this)) {
                DisplayPreferences.setEnabled(this, false); stopService(new Intent(this, DisplayService.class));
            } else {
                if (!UsageRepository.hasAccess(this) || !DisplayService.canNotify(this)) {
                    feedback("Allow usage access and notifications first."); return;
                }
                try { DisplayPreferences.setEnabled(this, true); DisplayService.start(this); }
                catch (RuntimeException e) { DisplayPreferences.setEnabled(this, false); feedback("Couldn’t start the display. Please try again."); }
            }
            displayButton.setText(DisplayPreferences.enabled(this) ? "Pause lock-screen display" : "Show on lock screen");
        });
        displayButton.setEnabled(DisplayPreferences.enabled(this) || (access && notify)); add(displayButton, 0, 12);
        MaterialSwitch privacy = new MaterialSwitch(this);
        privacy.setText(R.string.lock_screen_app_names); privacy.setTextSize(16); privacy.setTextColor(getColor(R.color.on_surface));
        privacy.setMinHeight(dp(56)); privacy.setChecked(DisplayPreferences.showApps(this));
        privacy.setOnCheckedChangeListener((button, checked) -> {
            DisplayPreferences.setShowApps(this, checked);
            if (DisplayPreferences.enabled(this) && UsageRepository.hasAccess(this) && DisplayService.canNotify(this)) {
                try { DisplayService.start(this); } catch (RuntimeException e) { feedback("Reopen the app to update the lock-screen display."); }
            }
        }); add(privacy, 0, 4);
        add(text("When enabled, anyone looking at your lock screen may see your most-used apps.", 14, false, true), 0, 8);
        add(button("Notification settings", this::notificationSettings), 0, 28);
        add(text("Home screen", 20, true, false), 0, 4);
        add(text("The widget shows your total and three most-used apps. Tap it for the full breakdown.", 16, false, true), 0, 8);
        add(button("Preview displays", () -> startActivity(new Intent(this, DisplayPreviewActivity.class))), 0, 8);
        add(button("Add home-screen widget", () -> {
            AppWidgetManager manager = AppWidgetManager.getInstance(this);
            if (manager.isRequestPinAppWidgetSupported()) {
                boolean requested = manager.requestPinAppWidget(new ComponentName(this, ScreenTimeWidget.class), null, null);
                if (!requested) feedback("Hold your home screen, open Widgets, then choose Screen time.");
            } else feedback("Hold your home screen, open Widgets, then choose Screen time.");
        }), 0, 28);
        add(text("If the display stops updating", 20, true, false), 0, 4);
        add(text("Check the app’s background battery settings. If you force stop the app, open it again to resume updates.", 16, false, true), 0, 8);
        add(button("Open app settings", () -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))), 0, 20);
        add(text("Counts time while your screen is unlocked. App totals can differ during system screens or split-screen. Updates about every 30 seconds while enabled; Android may delay background updates.", 14, false, true), 0, 12);
        add(text("No account. No ads. No data uploads.", 14, true, true), 0, 0);
    }
    private void refresh() {
        if (reading || !resumed) return;
        reading = true;
        int version = renderVersion;
        worker.execute(() -> {
            UsageRepository.Snapshot snapshot = UsageRepository.read(getApplicationContext());
            ScreenTimeWidget.updateAll(getApplicationContext(), snapshot);
            main.post(() -> {
                reading = false;
                if (!resumed || isDestroyed()) return;
                if (version != renderVersion) { refresh(); return; }
                total.setText(snapshot.available ? UsageRepository.format(snapshot.total) : "Time unavailable");
                updated.setText(snapshot.available ? "Unlocked screen time · Updated " + DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(snapshot.updated)) : snapshot.message);
                appRows.removeAllViews();
                empty.setVisibility(snapshot.apps.isEmpty() ? View.VISIBLE : View.GONE);
                empty.setText(snapshot.available ? "No app activity recorded today." : snapshot.message);
                appsButton.setVisibility(snapshot.apps.size() > 5 ? View.VISIBLE : View.GONE);
                appsButton.setText(showAllApps ? "Show fewer apps" : "Show all " + snapshot.apps.size() + " apps");
                int count = showAllApps ? snapshot.apps.size() : Math.min(5, snapshot.apps.size());
                for (int index = 0; index < count; index++) {
                    UsageRepository.AppTime app = snapshot.apps.get(index);
                    LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(0, dp(10), 0, dp(10));
                    LinearLayout line = new LinearLayout(this); line.setGravity(Gravity.CENTER_VERTICAL);
                    TextView name = text(app.label, 16, true, false);
                    line.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
                    TextView duration = text(UsageRepository.format(app.millis), 14, false, true); duration.setPadding(dp(12), 0, 0, 0);
                    line.addView(duration); row.addView(line);
                    ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                    bar.setMax(1000); bar.setProgress((int) Math.min(1000, app.millis * 1000 / Math.max(1, snapshot.total)));
                    bar.setProgressTintList(ColorStateList.valueOf(getColor(R.color.primary)));
                    bar.setProgressBackgroundTintList(ColorStateList.valueOf(getColor(R.color.container)));
                    bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(6)); bp.topMargin = dp(6); row.addView(bar, bp);
                    row.setContentDescription(app.label + ", " + UsageRepository.format(app.millis)); row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
                    appRows.addView(row);
                }
            });
        });
    }
    private void notificationSettings() {
        open(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID, DisplayService.CHANNEL));
    }
    private void open(Intent intent) {
        try { startActivity(intent); } catch (RuntimeException e) { feedback("Open Android Settings and find this app’s permissions."); }
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 10) { render(); refresh(); }
    }
    private void feedback(String message) { Snackbar.make(content, message, Snackbar.LENGTH_LONG).show(); }
    private TextView text(String value, float size, boolean bold, boolean secondary) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size);
        view.setTextColor(getColor(secondary ? R.color.secondary_text : R.color.on_surface));
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return view;
    }
    private MaterialButton button(String label, Runnable action) {
        MaterialButton button = new MaterialButton(this); button.setText(label); button.setAllCaps(false);
        button.setTextSize(14); button.setMinHeight(dp(52)); button.setOnClickListener(view -> action.run()); return button;
    }
    private void add(View view, int top, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.topMargin = dp(top); params.bottomMargin = dp(bottom); content.addView(view, params);
    }
    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
}
