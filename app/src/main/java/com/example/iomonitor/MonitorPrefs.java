package com.example.iomonitor;

import android.content.Context;
import android.content.SharedPreferences;

final class MonitorPrefs {
    private static final String PREFS = "io_monitor";
    private static final String ENABLED = "enabled";

    private MonitorPrefs() {
    }

    static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(ENABLED, false);
    }

    static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(ENABLED, enabled).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
