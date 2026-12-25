package com.aerodrive.headunit;

public class AmbientPreviewLayoutTest {
    public static void main(String[] args) {
        checkCover(2000, 1200);
        checkCover(700, 1200);
        checkCover(1200, 600);
        checkCover(830, 1200);
        checkPanel(2000, 1200, 8, 992);
        checkPanel(700, 1200, 8, 342);
        checkPanel(1200, 600, 8, 584);
        checkPanel(1600, 500, 8, 484);
        checkPanel(1000, 600, 8, 492);
        checkPanel(10, 10, 8, 0);
        checkFit(700, 1200);
        checkFit(1200, 600);
        System.out.println("Ambient preview layout checks passed");
    }

    private static void checkPanel(int width, int height, int margin, int expected) {
        int side = AmbientPreviewLayout.panelSize(width, height, margin);
        if (side != expected || side + margin > Math.max(width / 2, margin) ||
                side + 2 * margin > Math.max(height, 2 * margin))
            throw new AssertionError("Square panel must fit and end no farther than the window center");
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
