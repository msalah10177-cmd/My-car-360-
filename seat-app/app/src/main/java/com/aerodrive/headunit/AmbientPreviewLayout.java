package com.aerodrive.headunit;

final class AmbientPreviewLayout {
    static boolean isFullScreen(int width, int height, int displayWidth, int displayHeight, boolean multiWindow) {
        return !multiWindow && width > height && width >= displayWidth * .9f && height >= displayHeight * .9f;
    }

    static int panelHeight(int height, int margin, int maxHeight) {
        return Math.max(0, Math.min(maxHeight, Math.min(height * 35 / 100, height - 2 * margin)));
    }

    static int bottomInset(int height, int margin, int desiredInset) {
        return Math.max(0, Math.min(desiredInset, height - 2 * margin));
    }

    static float contentScale(int availableHeight, int contentHeight) {
        return contentHeight <= 0 ? 1f : Math.max(0f, Math.min(1f, (float) availableHeight / contentHeight));
    }

    static float lightingIntensity(float intensity, boolean floor) {
        float clamped = Math.max(0f, Math.min(1f, intensity));
        float boosted = (float) Math.sqrt(clamped);
        return floor ? boosted : .65f * boosted + .35f * clamped;
    }

    static float[] splitMaskBounds(float left, float top, float right, float bottom) {
        // The split artwork places the original interior at y=247 in a 1024px square.
        float height = bottom - top;
        float maskTop = top + height * 247f / 1024f;
        return new float[] {left, maskTop, right, maskTop + height * 941f / 1672f};
    }

    static float[] bounds(int width, int height, int imageWidth, int imageHeight, boolean cover) {
        float sx = (float) width / imageWidth;
        float sy = (float) height / imageHeight;
        float scale = cover ? Math.max(sx, sy) : Math.min(sx, sy);
        float w = imageWidth * scale;
        float h = imageHeight * scale;
        return new float[] {(width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f};
    }
}
