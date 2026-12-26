package com.aerodrive.headunit;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

final class CanbusDiagnosticRecorder {
    private static final int MAX_CHARS = 200_000;
    private static final long MIN_INTERVAL_MS = 150;
    private final StringBuilder report = new StringBuilder();
    private final Map<Integer, String> lastValues = new HashMap<>();
    private final Map<Integer, Long> lastTimes = new HashMap<>();
    private final long startedAt;
    private int dropped;

    CanbusDiagnosticRecorder(long startedAt, Integer profile) {
        this.startedAt = startedAt;
        report.append("FYT CAN diagnostics; profile=").append(profile == null ? "unknown" : profile)
            .append("; elapsed milliseconds; codes 0-255 and 1000-1100\n")
            .append("Raw values, not verified vehicle readings. Strings omitted; changes may be throttled.\n");
    }

    synchronized void marker(String label, long now) {
        append((now - startedAt) + "ms MARK " + label + "\n", MAX_CHARS);
    }

    synchronized void record(int code, int[] ints, float[] floats, boolean hasStrings, long now) {
        if ((ints == null || ints.length == 0) && (floats == null || floats.length == 0) && !hasStrings) return;
        String value = "ints=" + Arrays.toString(ints == null ? new int[0] : Arrays.copyOf(ints, Math.min(16, ints.length)))
            + " floats=" + Arrays.toString(floats == null ? new float[0] : Arrays.copyOf(floats, Math.min(16, floats.length)))
            + (hasStrings ? " strings=omitted" : "")
            + ((ints != null && ints.length > 16) || (floats != null && floats.length > 16) ? " truncated" : "");
        if (value.equals(lastValues.get(code))) return;
        Long last = lastTimes.get(code);
        if (last != null && now - last < MIN_INTERVAL_MS) {
            dropped++;
            return;
        }
        lastValues.put(code, value);
        lastTimes.put(code, now);
        append((now - startedAt) + "ms code=" + code + " " + value + "\n", MAX_CHARS - 10_000);
    }

    synchronized void note(String text, long now) {
        append((now - startedAt) + "ms " + text + "\n", MAX_CHARS);
    }

    private void append(String line, int limit) {
        if (report.length() + line.length() > limit) {
            dropped++;
            return;
        }
        report.append(line);
    }

    synchronized String report() {
        return report.toString() + "Dropped or throttled entries: " + dropped + "\n";
    }
}
