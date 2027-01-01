package com.aerodrive.headunit;

/** Decides when the CarLink waiting screen may be covered by the SEAT wallpaper. */
final class CarLinkStatus {
    private int waitingSamples;
    private boolean manuallyRevealed;

    boolean showWallpaper(int linkType) {
        if (linkType == 1 || linkType == 2) {
            waitingSamples = 0;
            manuallyRevealed = false;
            return false;
        }
        if (linkType != 0) {
            waitingSamples = 0;
            return false;
        }
        waitingSamples = Math.min(waitingSamples + 1, 2);
        return waitingSamples >= 2 && !manuallyRevealed;
    }

    void reveal() {
        manuallyRevealed = true;
    }
}
