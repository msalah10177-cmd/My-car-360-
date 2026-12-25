package com.aerodrive.headunit;

final class SnapshotTiming {
    static long delay(Long lastDispatchAt, long now, long interval) {
        return lastDispatchAt == null ? 0 : Math.max(0, interval - (now - lastDispatchAt));
    }
}
