package com.aerodrive.headunit;

public class AmbientSizingTest {
    public static void main(String[] args) {
        require(AmbientSizingKt.useCompactAmbientLayout(710, 0.37f, false));
        require(AmbientSizingKt.useCompactAmbientLayout(400, 1f, false));
        require(AmbientSizingKt.useCompactAmbientLayout(1200, 1f, true));
        require(!AmbientSizingKt.useCompactAmbientLayout(1200, 1f, false));
        require(!AmbientSizingKt.useCompactAmbientLayout(700, 0.6f, false));
        System.out.println("Ambient sizing checks passed");
    }

    private static void require(boolean value) {
        if (!value) throw new AssertionError("Unexpected ambient layout");
    }
}
