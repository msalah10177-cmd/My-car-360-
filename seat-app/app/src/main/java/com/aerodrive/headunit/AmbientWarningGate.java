package com.aerodrive.headunit;

/** Tracks fresh, stationary GPS samples without treating them as proof of Park. */
final class AmbientWarningGate {
    private static final long FRESH_MS = 3000;
    private static final long STATIONARY_MS = 5000;
    private long sampleAt = -1;
    private long stationarySince = -1;
    private int alarms;
    private int handled;

    void sample(long now, boolean stationary) {
        if (!stationary || (sampleAt >= 0 && (now < sampleAt || now - sampleAt > FRESH_MS))) {
            stationarySince = -1;
        }
        sampleAt = stationary ? now : -1;
        if (stationary && stationarySince < 0) stationarySince = now;
    }

    void alarms(int value) {
        alarms = value;
        handled &= value;
    }

    boolean stationary(long now) {
        return sampleAt >= 0 && stationarySince >= 0 && now >= sampleAt
                && now - sampleAt <= FRESH_MS && now - stationarySince >= STATIONARY_MS;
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
