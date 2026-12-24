package com.aerodrive.headunit;

/** Tracks fresh zero-speed readings without treating them as proof of Park. */
final class AmbientWarningGate {
    private static final long FRESH_MS = 3000;
    private long sampleAt = -1;
    private int alarms;
    private int handled;

    void sample(long now, boolean zeroSpeed) {
        sampleAt = zeroSpeed ? now : -1;
    }

    void alarms(int value) {
        alarms = value;
        handled &= value;
    }

    boolean zeroSpeed(long now) {
        return sampleAt >= 0 && now >= sampleAt && now - sampleAt <= FRESH_MS;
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

    static int fadeChannel(int step) {
        int phase = step % 11;
        int level = phase <= 5 ? phase : 10 - phase;
        return level * 255 / 5;
    }
}
