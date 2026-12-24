package com.aerodrive.headunit;

public class AmbientPreviewLayoutTest {
    public static void main(String[] args) {
        if (AmbientPreviewLayout.height(false, 600, 360) != 360)
            throw new AssertionError("Split preview must end above the controls");
        if (AmbientPreviewLayout.height(true, 600, 360) != 600)
            throw new AssertionError("Full-screen preview keeps the full window");
        if (AmbientPreviewLayout.height(false, 600, 0) != 600)
            throw new AssertionError("Wait for controls to be laid out");
        if (AmbientPreviewLayout.height(false, 600, 700) != 600)
            throw new AssertionError("Preview cannot exceed the window");
        System.out.println("Ambient preview layout checks passed");
    }
}
