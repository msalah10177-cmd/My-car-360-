package com.aerodrive.headunit;

public class AmbientPreviewLayoutTest {
    public static void main(String[] args) {
        if (AmbientPreviewLayout.isFullScreen(740, 1200, 740, 1200, false) ||
                AmbientPreviewLayout.isFullScreen(740, 1200, 2000, 1200, false) ||
                AmbientPreviewLayout.isFullScreen(2000, 1200, 2000, 1200, true) ||
                !AmbientPreviewLayout.isFullScreen(2000, 1200, 2000, 1200, false))
            throw new AssertionError("Narrow split windows must not be mistaken for full-screen when display metrics are window-scoped");
        checkCover(2000, 1200);
        checkCover(700, 1200);
        checkCover(1200, 600);
        checkCover(830, 1200);
        checkSplitFill(740, 1200);
        checkSplitFill(700, 1200);
        checkSplitFill(830, 1200);
        checkPanel(1200, 8, 160, 160);
        checkPanel(500, 8, 160, 160);
        checkPanel(300, 8, 160, 105);
        checkPanel(10, 8, 160, 0);
        checkAdaptivePanel(1200, 8, 56, 160, 135);
        checkAdaptivePanel(300, 8, 56, 160, 135);
        checkAdaptivePanel(150, 8, 56, 160, 200);
        if (AmbientPreviewLayout.bottomInset(10, 8, 56) != 0 ||
                AmbientPreviewLayout.contentScale(100, 0) != 1f)
            throw new AssertionError("Small windows and empty content must be safe");
        checkFit(700, 1200);
        checkFit(1200, 600);
        checkSplitMask();
        System.out.println("Ambient preview layout checks passed");
    }

    private static void checkAdaptivePanel(int height, int margin, int desiredInset, int maxHeight, int contentHeight) {
        int bottom = AmbientPreviewLayout.bottomInset(height, margin, desiredInset);
        int panel = AmbientPreviewLayout.panelHeight(height - bottom + margin, margin, maxHeight);
        float scale = AmbientPreviewLayout.contentScale(panel, contentHeight);
        if (bottom != desiredInset || panel + bottom + margin > height ||
                scale <= 0 || scale > 1 || contentHeight * scale > panel + .001f)
            throw new AssertionError("Raised panel and scaled controls must fit without scrolling");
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

    private static void checkSplitFill(int width, int height) {
        float[] bounds = AmbientPreviewLayout.bounds(width, height, 984, 1598, true);
        if (bounds[0] > .01f || bounds[1] > .01f || bounds[2] < width - .01f || bounds[3] < height - .01f)
            throw new AssertionError("Split image must fill the window");
        if (Math.abs((bounds[2] - bounds[0]) / (bounds[3] - bounds[1]) - 984f / 1598f) > .0001f)
            throw new AssertionError("Split image must retain its proportions");
        float leftDoorX = bounds[0] + 100f / 984f * (bounds[2] - bounds[0]);
        float rightDoorX = bounds[0] + 884f / 984f * (bounds[2] - bounds[0]);
        float dashboardY = bounds[1] + 669f / 1598f * (bounds[3] - bounds[1]);
        float selectorY = bounds[1] + .419f * (bounds[3] - bounds[1]);
        if (leftDoorX <= 0 || rightDoorX >= width || Math.abs(dashboardY - selectorY) > 1f)
            throw new AssertionError("Doors and dashboard must remain visible and selectors track the image");
    }

    private static void checkFit(int width, int height) {
        float[] bounds = AmbientPreviewLayout.bounds(width, height, 1672, 941, false);
        if (bounds[0] < -0.01f || bounds[1] < -0.01f || bounds[2] > width + 0.01f || bounds[3] > height + 0.01f)
            throw new AssertionError("Split preview must show both doors");
        if (Math.abs(bounds[0] + bounds[2] - width) > 0.01f || Math.abs(bounds[1] + bounds[3] - height) > 0.01f)
            throw new AssertionError("Split preview must remain centered");
    }
}
