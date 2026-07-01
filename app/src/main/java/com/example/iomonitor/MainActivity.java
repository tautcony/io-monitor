package com.example.iomonitor;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private IoSampler sampler;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sampler = new IoSampler(getFilesDir());
        requestNotificationPermission();
        setContentView(createContent());
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private View createContent() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(32, 40, 32, 32);

        TextView title = new TextView(this);
        title.setText("IO Monitor");
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        root.addView(title, fullWidth());

        status = new TextView(this);
        status.setTextSize(14);
        status.setPadding(0, 24, 0, 24);
        root.addView(status, fullWidth());

        Button permission = new Button(this);
        permission.setText("Open overlay permission");
        permission.setOnClickListener(v -> openOverlayPermission());
        root.addView(permission, fullWidth());

        Button start = new Button(this);
        start.setText("Start floating monitor");
        start.setOnClickListener(v -> {
            MonitorPrefs.setEnabled(this, true);
            IoMonitorService.start(this);
            refreshStatus();
        });
        root.addView(start, fullWidth());

        Button stop = new Button(this);
        stop.setText("Stop");
        stop.setOnClickListener(v -> {
            MonitorPrefs.setEnabled(this, false);
            IoMonitorService.stop(this);
            refreshStatus();
        });
        root.addView(stop, fullWidth());

        return root;
    }

    private void refreshStatus() {
        boolean overlay = Settings.canDrawOverlays(this);
        String sample = sampler.formatForOverlay();
        status.setText("Overlay permission: " + overlay
                + "\nBoot auto start: " + MonitorPrefs.isEnabled(this)
                + "\n\n" + sample
                + "\n\nReadable on this build is shown after src; denied sources are shown after deny.");
    }

    private void openOverlayPermission() {
        Intent intent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    private static LinearLayout.LayoutParams fullWidth() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
