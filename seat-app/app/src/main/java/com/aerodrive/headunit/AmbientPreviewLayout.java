package com.aerodrive.headunit;

final class AmbientPreviewLayout {
    static int height(boolean fullScreen, int containerHeight, int controlsTop) {
        if (fullScreen || controlsTop <= 0) return containerHeight;
        return Math.min(containerHeight, controlsTop);
    }
}
