package com.aerodrive.headunit;

/** Decides from preview samples whether the reverse camera is sending a picture. */
final class CameraSignalDetector {
    // A blank "no signal" screen is one flat colour; a real picture varies far more than this.
    static final double MIN_DETAIL = 12;
    static final int SAMPLES_ON = 2;
    static final int SAMPLES_OFF = 4;

    static final long RETRY_MS = 3_000;
    static final long STALL_MS = 8_000;
    static final long WAKE_WINDOW_MS = 120_000;
    static final long BLANK_AFTER_WAKE_MS = 6_000;
    static final long BLANK_MS = 30_000;

    private boolean signal;
    private int streak;

    /**
     * Whether the camera should be closed and opened again. After a long sleep the driver can drop the
     * camera, stop sending frames, or keep sending blank ones until it is reopened.
     */
    static boolean shouldReopen(boolean open, boolean opening, boolean picture,
                                long sinceOpen, long sinceFrame, long sinceWake) {
        if (!open && !opening) return sinceOpen > RETRY_MS;
        if (Math.min(sinceOpen, sinceFrame) > STALL_MS) return true;
        return !picture && sinceOpen > (sinceWake < WAKE_WINDOW_MS ? BLANK_AFTER_WAKE_MS : BLANK_MS);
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
