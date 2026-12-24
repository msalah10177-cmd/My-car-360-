package com.aerodrive.headunit;

final class AmbientPreviewLayout {
    static float[] bounds(int width, int height, int imageWidth, int imageHeight) {
        float scale = Math.max((float) width / imageWidth, (float) height / imageHeight);
        float w = imageWidth * scale;
        float h = imageHeight * scale;
        return new float[] {(width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f};
    }
}
