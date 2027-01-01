package com.aerodrive.headunit;

/** Decides from preview samples whether the reverse camera is sending a picture. */
final class CameraSignalDetector {
    // A blank "no signal" screen is one flat colour; a real picture varies far more than this.
    static final double MIN_DETAIL = 12;
    static final int SAMPLES_ON = 2;
    static final int SAMPLES_OFF = 4;
    static final long RETRY_MS = 3_000;
    static final long FROZEN_MS = 5_000;

    /** A camera that looks open but has delivered no frame for a while is as good as closed. */
    static boolean needsReopen(boolean open, long sinceOpenMs, long sinceFrameMs) {
        return open ? Math.min(sinceOpenMs, sinceFrameMs) > FROZEN_MS : sinceOpenMs > RETRY_MS;
    }

    private boolean signal;
    private int streak;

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
