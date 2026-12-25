package com.aerodrive.headunit;

public class AmbientPreviewLayoutTest {
    public static void main(String[] args) {
        checkCover(2000, 1200);
        checkCover(700, 1200);
        checkCover(1200, 600);
        checkCover(830, 1200);
        checkPanel(1200, 8, 160, 160);
        checkPanel(500, 8, 160, 160);
        checkPanel(300, 8, 160, 105);
        checkPanel(10, 8, 160, 0);
        checkFit(700, 1200);
        checkFit(1200, 600);
        checkSplitMask();
        System.out.println("Ambient preview layout checks passed");
    }

    private static void checkSplitMask() {
        float[] mask = AmbientPreviewLayout.splitMaskBounds(-100, 50, 924, 1074);
        if (Math.abs(mask[0] + 100) > .01f || Math.abs(mask[1] - 297) > .01f ||
                Math.abs(mask[2] - 924) > .01f ||
                Math.abs(mask[3] - (297f + 1024f * 941f / 1672f)) > .01f)
            throw new AssertionError("Split lighting mask must align with the artwork at any position");
    }

    private static void checkPanel(int height, int margin, int maxHeight, int expected) {
        int panelHeight = AmbientPreviewLayout.panelHeight(height, margin, maxHeight);
        if (panelHeight != expected || panelHeight > maxHeight ||
                panelHeight + 2 * margin > Math.max(height, 2 * margin))
            throw new AssertionError("Bottom bar must fit and stay compact");
    }

    private static void checkCover(int width, int height) {
        float[] bounds = AmbientPreviewLayout.bounds(width, height, 1672, 941, true);
        if (bounds[0] > 0.01f || bounds[1] > 0.01f || bounds[2] < width - 0.01f || bounds[3] < height - 0.01f)
            throw new AssertionError("Preview must cover the entire window");
        if (Math.abs(bounds[0] + bounds[2] - width) > 0.01f || Math.abs(bounds[1] + bounds[3] - height) > 0.01f)
            throw new AssertionError("Preview must remain centered");
        if (Math.abs((bounds[2] - bounds[0]) / (bounds[3] - bounds[1]) - 1672f / 941f) > 0.0001f)
            throw new AssertionError("Preview must preserve its aspect ratio");
    }

    private static void checkFit(int width, int height) {
        float[] bounds = AmbientPreviewLayout.bounds(width, height, 1672, 941, false);
        if (bounds[0] < -0.01f || bounds[1] < -0.01f || bounds[2] > width + 0.01f || bounds[3] > height + 0.01f)
            throw new AssertionError("Split preview must show both doors");
        if (Math.abs(bounds[0] + bounds[2] - width) > 0.01f || Math.abs(bounds[1] + bounds[3] - height) > 0.01f)
            throw new AssertionError("Split preview must remain centered");
    }
}
