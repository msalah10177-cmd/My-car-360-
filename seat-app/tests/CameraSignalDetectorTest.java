package com.aerodrive.headunit;

public class CameraSignalDetectorTest {
    public static void main(String[] args) {
        check(CameraSignalDetector.detail(new int[] {0xff0000ff, 0xff0000ff}) < 1, "flat colour has no detail");
        check(CameraSignalDetector.detail(new int[] {0xff000000, 0xffffffff}) > 100, "picture has detail");

        CameraSignalDetector detector = new CameraSignalDetector();
        check(!detector.update(true, 40), "one sample must not open the camera");
        check(detector.update(true, 40), "a steady picture opens the camera");
        for (int i = 1; i < CameraSignalDetector.SAMPLES_OFF; i++) {
            check(detector.update(true, 1), "a short dropout keeps the camera");
        }
        check(!detector.update(true, 1), "a blank screen closes the camera");

        detector.update(true, 40);
        detector.update(true, 40);
        for (int i = 0; i < CameraSignalDetector.SAMPLES_OFF; i++) detector.update(false, 40);
        check(!detector.update(false, 40), "a frozen frame closes the camera");
        check(!CameraSignalDetector.needsReopen(true, 60_000, 100), "a live camera stays open");
        check(!CameraSignalDetector.needsReopen(true, 1_000, 60_000), "a new connection gets time to start");
        check(CameraSignalDetector.needsReopen(true, 60_000, 60_000), "a silent camera is reopened");
        check(CameraSignalDetector.needsReopen(false, 4_000, 60_000), "a closed camera is retried");
        System.out.println("Camera signal detector checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
