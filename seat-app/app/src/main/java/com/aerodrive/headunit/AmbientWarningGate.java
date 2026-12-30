package com.aerodrive.headunit;

import java.util.Locale;

/** Tracks warning conditions already shown until they clear. */
final class AmbientWarningGate {
    private static final int[] PANEL_PULSE_LEVELS = {0, 2, 4, 5, 4, 2, 0, 2, 4, 5, 4, 2, 0};
    private int alarms;
    private int handled;

    static int panelPulseCount() {
        return PANEL_PULSE_LEVELS.length;
    }

    static int panelPulseLevel(int index) {
        return PANEL_PULSE_LEVELS[index];
    }

    void alarms(int value) {
        alarms = value;
        handled &= value;
    }

    boolean hasPending() {
        return (alarms & ~handled) != 0;
    }

    boolean hasAlarm() {
        return alarms != 0;
    }

    void markHandled() {
        handled |= alarms;
    }

    void rearm() {
        handled = 0;
    }

    static String[] restoreCommands(int color, int brightness, boolean power) {
        return new String[] {
                power ? "0701" : "0700",
                String.format(Locale.ROOT, "0200%02X", Math.max(0, Math.min(10, brightness))),
                String.format(Locale.ROOT, "06%06X", color & 0xFFFFFF)
        };
    }
}
