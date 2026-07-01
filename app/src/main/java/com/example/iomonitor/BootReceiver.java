package com.example.iomonitor;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!MonitorPrefs.isEnabled(context) || !Settings.canDrawOverlays(context)) {
            return;
        }
        IoMonitorService.start(context);
    }
}
