package com.aerodrive.headunit;

final class AmbientPreviewLayout {
    static float[] bounds(int width, int height, int imageWidth, int imageHeight, boolean cover) {
        float sx = (float) width / imageWidth;
        float sy = (float) height / imageHeight;
        float scale = cover ? Math.max(sx, sy) : Math.min(sx, sy);
        float w = imageWidth * scale;
        float h = imageHeight * scale;
        return new float[] {(width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f};
    }
}
