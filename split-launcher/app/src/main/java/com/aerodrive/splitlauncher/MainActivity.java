package com.aerodrive.splitlauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    static final String SEAT_PACKAGE = "com.aerodrive.headunit";
    static final String PREFS = "split_launcher";
    static final String CARLINK_PACKAGE = "carlink_package";
    private TextView status;
    private boolean attemptedAutoStart;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(32, 24, 32, 24);
        layout.setBackgroundColor(Color.rgb(16, 24, 39));
        TextView title = new TextView(this);
        title.setText("SEAT Split");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28);
        layout.addView(title);
        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(16);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 16, 0, 16);
        layout.addView(status);
        addButton(layout, "1. Enable accessibility", () ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addButton(layout, "2. Choose CarLink", this::chooseCarLink);
        addButton(layout, "Open SEAT + CarLink", this::startSplit);
        setContentView(layout);
    }

    private void addButton(LinearLayout layout, String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(v -> action.run());
        layout.addView(button);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
        if (!attemptedAutoStart) {
            attemptedAutoStart = true;
            if (SplitAccessibilityService.isConnected() && selectedPackage() != null) {
                startSplit();
            }
        }
    }

    private String selectedPackage() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getString(CARLINK_PACKAGE, null);
    }

    private void updateStatus() {
        String selected = selectedPackage();
        String label = selected == null ? "Not selected" : selected;
        if (selected != null) {
            try {
                PackageManager pm = getPackageManager();
                label = pm.getApplicationLabel(pm.getApplicationInfo(selected, 0)).toString();
            } catch (PackageManager.NameNotFoundException ignored) {
                label = selected + " (not installed)";
            }
        }
        status.setText("Accessibility: " + (SplitAccessibilityService.isConnected() ? "enabled" : "not enabled")
                + "\nCarLink: " + label
                + "\nExit any existing split screen before starting."
                + "\nSystem bars and exact sizing depend on the head unit.");
    }

    private void chooseCarLink() {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = getPackageManager();
        List<ResolveInfo> matches = pm.queryIntentActivities(query, 0);
        List<ResolveInfo> apps = new ArrayList<>();
        for (ResolveInfo match : matches) {
            String pkg = match.activityInfo.packageName;
            if (!pkg.equals(getPackageName()) && !pkg.equals(SEAT_PACKAGE)) {
                apps.add(match);
            }
        }
        apps.sort(Comparator.comparing((ResolveInfo item) ->
                !item.loadLabel(pm).toString().toLowerCase(Locale.ROOT).contains("carlink"))
                .thenComparing(item -> item.loadLabel(pm).toString(), String.CASE_INSENSITIVE_ORDER));
        if (apps.isEmpty()) {
            toast("No other launchable apps were found.");
            return;
        }
        String[] labels = new String[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            ResolveInfo app = apps.get(i);
            labels[i] = app.loadLabel(pm) + " (" + app.activityInfo.packageName + ")";
        }
        new AlertDialog.Builder(this).setTitle("Choose the original CarLink app")
                .setItems(labels, (dialog, which) -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putString(CARLINK_PACKAGE, apps.get(which).activityInfo.packageName).apply();
                    updateStatus();
                }).setNegativeButton("Cancel", null).show();
    }

    private void startSplit() {
        if (isInMultiWindowMode()) {
            toast("Exit the current split screen first, then reopen SEAT Split.");
            return;
        }
        String selected = selectedPackage();
        if (selected == null) {
            toast("Choose the installed CarLink app first.");
            return;
        }
        SplitAccessibilityService service = SplitAccessibilityService.instance();
        if (service == null) {
            toast("Enable the SEAT Split accessibility service first.");
            return;
        }
        if (service.openSplit(selected)) finish();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
