package com.screentimedisplay.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
public final class RestoreReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) return;
        if (DisplayPreferences.enabled(context) && UsageRepository.hasAccess(context) && DisplayService.canNotify(context)) {
            try { DisplayService.start(context); }
            catch (RuntimeException ignored) { /* OEM may require reopening the app; never bypass OS restrictions. */ }
        }
    }
}
