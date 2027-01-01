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
        long asleepLongAgo = CameraSignalDetector.WAKE_WINDOW_MS + 1;
        check(!CameraSignalDetector.longSleep(299_999), "short sleeps do not request video channels");
        check(CameraSignalDetector.longSleep(300_000), "five-minute sleep permits video channel recovery");
        check(CameraSignalDetector.shouldReopen(true, false, false, 7_000, 0, 10_000),
                "blank frames after wake reopen the camera");
        check(!CameraSignalDetector.shouldReopen(true, false, false, 7_000, 0, asleepLongAgo),
                "a blank camera is retried less often later");
        check(!CameraSignalDetector.shouldReopen(true, false, false, 31_000, 0, asleepLongAgo),
                "a blank camera is not reopened too often during normal use");
        check(CameraSignalDetector.shouldReopen(true, false, false, 61_000, 0, asleepLongAgo),
                "a blank camera is still retried later");
        check(!CameraSignalDetector.shouldReopen(true, false, true, 60_000, 0, 10_000),
                "a working picture is never reopened");
        check(CameraSignalDetector.shouldReopen(true, false, true, 60_000, 9_000, asleepLongAgo),
                "a stalled camera is reopened");
        for (int saved : new int[] {0, 1, 6, CameraSignalDetector.MAX_CHANNEL}) {
            java.util.Set<Integer> tried = new java.util.HashSet<>();
            for (int attempt = 0; attempt < CameraSignalDetector.MAX_CHANNEL; attempt++) {
                int channel = CameraSignalDetector.probeChannel(saved, attempt);
                check(channel > 0 && channel <= CameraSignalDetector.MAX_CHANNEL && tried.add(channel),
                        "every channel is tried once");
                if (saved > 0 && attempt == 0) check(channel == saved, "the working channel is tried first");
            }
            check(CameraSignalDetector.probeChannel(saved, CameraSignalDetector.MAX_CHANNEL) == 0, "probing ends");
        }
        System.out.println("Camera signal detector checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
