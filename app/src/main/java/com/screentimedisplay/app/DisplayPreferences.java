package com.screentimedisplay.app;

import android.content.Context;
public final class DisplayPreferences {
    private DisplayPreferences() {}
    public static boolean enabled(Context context) { return context.getSharedPreferences("display", 0).getBoolean("enabled", false); }
    public static void setEnabled(Context context, boolean enabled) { context.getSharedPreferences("display", 0).edit().putBoolean("enabled", enabled).apply(); }
    public static boolean showApps(Context context) { return context.getSharedPreferences("display", 0).getBoolean("lock_apps", false); }
    public static void setShowApps(Context context, boolean value) { context.getSharedPreferences("display", 0).edit().putBoolean("lock_apps", value).apply(); }
}
