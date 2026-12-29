package com.screentimedisplay.app;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.button.MaterialButton;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Show the actual widget layouts with either sample data or a local usage snapshot. */
public final class DisplayPreviewActivity extends AppCompatActivity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout content;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        boolean light = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(light);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightNavigationBars(light);
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(getColor(R.color.surface));
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(16), dp(24), dp(24)); scroll.addView(content); setContentView(scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        ViewCompat.requestApplyInsets(scroll);
        boolean sample = getIntent().getBooleanExtra("sample", false) || !UsageRepository.hasAccess(this);
        label(sample ? "Sample day" : "Display previews", 28, false, 8);
        label(sample ? "Fictional usage. No access to your activity is needed for this preview."
                : "Today’s usage on this phone.", 16, true, 20);
        MaterialButton back = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        back.setText(R.string.back_to_screen_time); back.setAllCaps(false);
        back.setMinHeight(dp(48)); back.setOnClickListener(view -> finish()); content.addView(back);
        if (sample) {
            long minute = 60_000L;
            show(new UsageRepository.Snapshot(true, "", 162 * minute, System.currentTimeMillis(),
                    java.util.Arrays.asList(
                            new UsageRepository.AppTime("Reader", "sample:reader", 68 * minute),
                            new UsageRepository.AppTime("Messages", "sample:messages", 41 * minute),
                            new UsageRepository.AppTime("Maps", "sample:maps", 23 * minute))));
            return;
        }
        worker.execute(() -> {
            UsageRepository.Snapshot snapshot = UsageRepository.read(getApplicationContext());
            runOnUiThread(() -> { if (!isDestroyed()) show(snapshot); });
        });
    }
    private void show(UsageRepository.Snapshot snapshot) {
        // AppCompat's inflation factory substitutes views that RemoteViews cannot reflect into.
        Context remoteContext = getApplicationContext();
        android.widget.FrameLayout remoteParent = new android.widget.FrameLayout(remoteContext);
        int width = Math.min(360, Math.max(240, (int) (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density) - 48));
        label("Home screen", 20, false, 12);
        addPreview(DisplayViews.widget(remoteContext, snapshot, width, 220).apply(remoteContext, remoteParent), width, 220);
        label("Compact", 16, true, 8);
        addPreview(DisplayViews.widget(remoteContext, snapshot, 180, 120).apply(remoteContext, remoteParent), 180, 120);
        label("Lock screen", 20, false, 8);
        label("Android adds the notification frame and controls. App names follow your lock-screen setting.", 14, true, 12);
        // Notification text appearances are designed for the system notification surface.
        Configuration notificationConfiguration = new Configuration(getResources().getConfiguration());
        notificationConfiguration.uiMode = (notificationConfiguration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
        Context notificationContext = remoteContext.createConfigurationContext(notificationConfiguration);
        boolean showApps = DisplayPreferences.showApps(this);
        android.widget.FrameLayout notificationParent = new android.widget.FrameLayout(notificationContext);
        addNotification(DisplayViews.notification(notificationContext, snapshot, false, false).apply(notificationContext, notificationParent), width);
        label("Expanded", 16, true, 8);
        addNotification(DisplayViews.notification(notificationContext, snapshot, true, showApps).apply(notificationContext, notificationParent), width);
    }
    private void addPreview(View view, int width, int height) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(width), dp(height));
        p.gravity = Gravity.CENTER_HORIZONTAL; p.bottomMargin = dp(20); content.addView(view, p);
    }
    private void addNotification(View view, int width) {
        LinearLayout frame = new LinearLayout(this); frame.setOrientation(LinearLayout.VERTICAL);
        frame.setPadding(dp(16), dp(12), dp(16), dp(12));
        android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
        background.setColor(android.graphics.Color.WHITE); background.setCornerRadius(dp(16)); frame.setBackground(background);
        frame.addView(view); addPreview(frame, width, -2);
    }
    private void label(String text, int size, boolean secondary, int bottom) {
        TextView label = new TextView(this); label.setText(text); label.setTextSize(size);
        label.setTextColor(getColor(secondary ? R.color.secondary_text : R.color.on_surface));
        label.setTypeface(android.graphics.Typeface.create("sans-serif", secondary
                ? android.graphics.Typeface.NORMAL : android.graphics.Typeface.BOLD));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = dp(bottom); content.addView(label, p);
    }
    private int dp(int value) { return value < 0 ? value : Math.round(value * getResources().getDisplayMetrics().density); }
    @Override protected void onDestroy() { worker.shutdownNow(); super.onDestroy(); }
}
