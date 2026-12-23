package com.aerodrive.headunit;

public class AmbientWarningGateTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        AmbientWarningGate gate = new AmbientWarningGate();
        gate.alarms(1);
        check(gate.hasPending() && !gate.stationary(0), "no GPS fix must not count as stationary");
        gate.sample(0, true);
        gate.sample(2000, true);
        gate.sample(4000, true);
        check(!gate.stationary(4999), "stationary period must be at least five seconds");
        gate.sample(5000, true);
        check(gate.stationary(5000) && gate.hasPending(), "fresh stationary samples allow pending alarm");
        gate.markHandled();
        check(!gate.hasPending(), "an alarm only triggers once until it clears");
        gate.alarms(3);
        check(gate.hasPending(), "a new warning can trigger separately");
        gate.markHandled();
        gate.alarms(2);
        gate.alarms(3);
        check(gate.hasPending(), "a cleared and re-triggered warning is new");
        check(!gate.stationary(8001), "stale GPS must stop the warning");
        gate.sample(8001, true);
        check(!gate.stationary(8001), "a new fix after a gap must restart the stationary timer");
        gate.sample(10000, true);
        gate.sample(12000, true);
        gate.sample(13001, true);
        check(gate.stationary(13001), "continuous samples can establish stationary again");
        gate.sample(13002, false);
        check(!gate.stationary(13002), "movement or invalid GPS must immediately stop the warning");
        gate.alarms(0);
        check(!gate.hasAlarm() && !gate.hasPending(), "cleared warnings must stop");
        for (int cycle = 0; cycle < 2; cycle++) {
            int start = cycle * 11;
            check(AmbientWarningGate.fadeChannel(start) == 0, "fade starts dark");
            check(AmbientWarningGate.fadeChannel(start + 5) == 255, "fade reaches full yellow");
            check(AmbientWarningGate.fadeChannel(start + 10) == 0, "fade ends dark");
        }
        System.out.println("Ambient warning gate checks passed");
    }
}
