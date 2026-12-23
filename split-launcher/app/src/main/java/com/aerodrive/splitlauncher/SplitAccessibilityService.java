package com.aerodrive.splitlauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Toast;

import java.util.List;

public class SplitAccessibilityService extends AccessibilityService {
    private static SplitAccessibilityService connected;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String targetPackage;
    private boolean waitingForSeat;
    private final Runnable timeout = () -> fail("SEAT did not appear. Open it once and try again.");

    static boolean isConnected() {
        return connected != null;
    }

    static SplitAccessibilityService instance() {
        return connected;
    }

    @Override
    protected void onServiceConnected() {
        connected = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (connected == this) connected = null;
        cancelPending();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (connected == this) connected = null;
        cancelPending();
        super.onDestroy();
    }

    @Override
    public void onInterrupt() {
        if (targetPackage != null) fail("Split-screen launch was interrupted.");
    }

    boolean openSplit(String carlinkPackage) {
        cancelPending();
        Intent seat = getPackageManager().getLaunchIntentForPackage(MainActivity.SEAT_PACKAGE);
        Intent carlink = getPackageManager().getLaunchIntentForPackage(carlinkPackage);
        if (seat == null || carlink == null) {
            fail("SEAT or the selected CarLink app is not installed or cannot be opened.");
            return false;
        }
        targetPackage = carlinkPackage;
        waitingForSeat = true;
        handler.postDelayed(timeout, 10000);
        try {
            startActivity(seat.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            handler.postDelayed(this::checkActiveSeat, 1200);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            fail("Could not open SEAT: " + e.getMessage());
            return false;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (waitingForSeat && event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && MainActivity.SEAT_PACKAGE.contentEquals(event.getPackageName() == null ? "" : event.getPackageName())) {
            seatReady();
        }
    }

    private void checkActiveSeat() {
        if (!waitingForSeat) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        CharSequence pkg = root.getPackageName();
        if (pkg != null && MainActivity.SEAT_PACKAGE.contentEquals(pkg)) seatReady();
        root.recycle();
    }

    private void seatReady() {
        if (!waitingForSeat) return;
        waitingForSeat = false;
        handler.removeCallbacks(timeout);
        handler.postDelayed(() -> {
            if (targetPackage == null) return;
            AccessibilityNodeInfo root = getRootInActiveWindow();
            CharSequence pkg = root == null ? null : root.getPackageName();
            boolean seatIsActive = pkg != null && MainActivity.SEAT_PACKAGE.contentEquals(pkg);
            if (root != null) root.recycle();
            if (!seatIsActive) {
                fail("SEAT is no longer the active app. Please try again.");
                return;
            }
            if (!performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)) {
                fail("The head unit rejected the split-screen action.");
                return;
            }
            handler.postDelayed(this::openCarLink, 1500);
        }, 700);
    }

    private void openCarLink() {
        if (targetPackage == null) return;
        Intent carlink = getPackageManager().getLaunchIntentForPackage(targetPackage);
        if (carlink == null) {
            fail("The selected CarLink app is no longer available.");
            return;
        }
        try {
            startActivity(carlink.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            handler.postDelayed(this::verifyWindows, 2500);
        } catch (ActivityNotFoundException | SecurityException e) {
            fail("Could not open CarLink: " + e.getMessage());
        }
    }

    private void verifyWindows() {
        if (targetPackage == null) return;
        Rect seatBounds = null;
        Rect carlinkBounds = null;
        List<AccessibilityWindowInfo> windows = getWindows();
        for (AccessibilityWindowInfo window : windows) {
            if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo root = window.getRoot();
            if (root == null) continue;
            CharSequence pkg = root.getPackageName();
            Rect bounds = new Rect();
            window.getBoundsInScreen(bounds);
            if (MainActivity.SEAT_PACKAGE.contentEquals(pkg == null ? "" : pkg)) seatBounds = bounds;
            if (targetPackage.contentEquals(pkg == null ? "" : pkg)) carlinkBounds = bounds;
            root.recycle();
        }
        if (seatBounds == null || carlinkBounds == null
                || Rect.intersects(seatBounds, carlinkBounds)
                || seatBounds.right > carlinkBounds.left
                || Math.abs(seatBounds.width() - carlinkBounds.width())
                        > Math.max(seatBounds.width(), carlinkBounds.width()) / 10) {
            fail("Could not confirm a left/right 50/50 split. Check the head unit's layout.");
            return;
        }
        cancelPending();
    }

    private void fail(String message) {
        cancelPending();
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void cancelPending() {
        handler.removeCallbacksAndMessages(null);
        waitingForSeat = false;
        targetPackage = null;
    }
}
