package com.aerodrive.headunit;

public class CanbusDiagnosticRecorderTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        CanbusDiagnosticRecorder recorder = new CanbusDiagnosticRecorder(1000, 160);
        recorder.marker("Left indicator", 1200);
        recorder.record(42, new int[] {0}, null, false, 1210);
        recorder.record(42, new int[] {0}, null, false, 1400);
        recorder.record(42, new int[] {1}, null, false, 1250);
        recorder.record(42, new int[] {1}, new float[] {1.5f}, true, 1450);
        String report = recorder.report();
        check(report.contains("profile=160"), "profile is included");
        check(report.contains("200ms MARK Left indicator"), "markers contain elapsed time");
        check(report.contains("210ms code=42 ints=[0]"), "first reading is retained");
        check(report.contains("450ms code=42 ints=[1] floats=[1.5] strings=omitted"), "changed readings are retained without strings");
        check(!report.contains("400ms code=42"), "unchanged readings are suppressed");
        check(report.contains("Dropped or throttled entries: 1"), "throttling is visible");
        for (int i = 0; i < 12000; i++) recorder.record(i, new int[] {i}, null, false, 2000 + i);
        recorder.marker("Hazards", 15000);
        check(recorder.report().contains("MARK Hazards"), "report space is reserved for markers");
        System.out.println("CANBus diagnostic recorder checks passed");
    }
}
