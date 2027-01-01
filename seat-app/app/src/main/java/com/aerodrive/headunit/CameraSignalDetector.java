package com.aerodrive.headunit;

/** Decides from preview samples whether the reverse camera is sending a picture. */
final class CameraSignalDetector {
    // A blank "no signal" screen is one flat colour; a real picture varies far more than this.
    static final double MIN_DETAIL = 12;
    static final int SAMPLES_ON = 2;
    static final int SAMPLES_OFF = 3;

    static final long RETRY_MS = 3_000;
    static final long STALL_MS = 8_000;
    static final long WAKE_WINDOW_MS = 120_000;
    static final long BLANK_AFTER_WAKE_MS = 6_000;

    static final long PROBE_DELAY_MS = 3_000;
    static final long PROBE_MS = 5_000;
    static final int MAX_CHANNEL = 12;
    static final long LONG_SLEEP_MS = 300_000;

    private boolean signal;
    private int streak;

    static boolean longSleep(long durationMs) {
        return durationMs >= LONG_SLEEP_MS;
    }

    /**
     * The video channel to try on the given attempt: the one that worked before, then all the others.
     * Returns 0 when there are none left. The rear camera's channel differs between head units.
     */
    static int probeChannel(int saved, int attempt) {
        if (saved > 0) {
            if (attempt == 0) return saved;
            int channel = attempt < saved ? attempt : attempt + 1;
            return channel <= MAX_CHANNEL ? channel : 0;
        }
        return attempt < MAX_CHANNEL ? attempt + 1 : 0;
    }

    /**
     * Whether the camera should be closed and opened again. After a long sleep the driver can drop the
     * camera, stop sending frames, or keep sending blank ones until it is reopened.
     */
    static boolean shouldReopen(boolean open, boolean opening, boolean picture,
                                long sinceOpen, long sinceFrame, long sinceWake) {
        if (!open && !opening) return sinceOpen > RETRY_MS;
        if (Math.min(sinceOpen, sinceFrame) > STALL_MS) return true;
        // Blank is normal outside reverse, and reopening blocks the UI thread, so only do it just after wake.
        return !picture && sinceWake < WAKE_WINDOW_MS && sinceOpen > BLANK_AFTER_WAKE_MS;
    }

    /** Standard deviation of brightness across the sampled ARGB pixels. */
    static double detail(int[] pixels) {
        double sum = 0;
        double squares = 0;
        for (int pixel : pixels) {
            double luma = 0.299 * ((pixel >> 16) & 255) + 0.587 * ((pixel >> 8) & 255) + 0.114 * (pixel & 255);
            sum += luma;
            squares += luma * luma;
        }
        double mean = sum / pixels.length;
        return Math.sqrt(Math.max(0, squares / pixels.length - mean * mean));
    }

    /** A frozen last frame is not a signal, so stale frames count as no picture. */
    boolean update(boolean freshFrame, double detail) {
        boolean seen = freshFrame && detail >= MIN_DETAIL;
        if (seen == signal) {
            streak = 0;
        } else if (++streak >= (seen ? SAMPLES_ON : SAMPLES_OFF)) {
            signal = seen;
            streak = 0;
        }
        return signal;
    }

    void reset() {
        signal = false;
        streak = 0;
    }
}
