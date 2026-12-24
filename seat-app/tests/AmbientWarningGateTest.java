package com.aerodrive.headunit;

public class AmbientWarningGateTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        AmbientWarningGate gate = new AmbientWarningGate();
        gate.alarms(1);
        check(gate.hasPending() && !gate.zeroSpeed(0), "no GPS fix must not count as zero speed");
        gate.sample(0, true);
        check(gate.zeroSpeed(0) && gate.hasPending(), "a fresh zero reading is eligible immediately");
        check(gate.zeroSpeed(3000), "zero reading remains fresh at the limit");
        check(!gate.zeroSpeed(3001), "stale GPS must stop the warning");
        gate.sample(5000, true);
        check(gate.zeroSpeed(5000), "zero speed can resume after a gap");
        gate.markHandled();
        check(!gate.hasPending(), "an alarm only triggers once until it clears");
        gate.alarms(3);
        check(gate.hasPending(), "a new warning can trigger separately");
        gate.markHandled();
        gate.alarms(2);
        gate.alarms(3);
        check(gate.hasPending(), "a cleared and re-triggered warning is new");
        gate.sample(13002, false);
        check(!gate.zeroSpeed(13002), "movement or invalid GPS must immediately stop the warning");
        gate.alarms(0);
        check(!gate.hasAlarm() && !gate.hasPending(), "cleared warnings must stop");
        for (int cycle = 0; cycle < 2; cycle++) {
            int start = cycle * 11;
            check(AmbientWarningGate.fadeChannel(start) == 0, "fade starts dark");
            check(AmbientWarningGate.fadeChannel(start + 5) == 255, "fade reaches full yellow");
            check(AmbientWarningGate.fadeChannel(start + 10) == 0, "fade ends dark");
        }
        String[] restore = AmbientWarningGate.restoreCommands(0xFF123456, 7, true);
        check(restore[0].equals("0701") && restore[1].equals("020007") && restore[2].equals("06123456"),
                "restore power, saved brightness and color in order");
        String[] off = AmbientWarningGate.restoreCommands(0xFF00AA00, 99, false);
        check(off[0].equals("0700") && off[1].equals("02000A") && off[2].equals("0600AA00"),
                "interrupted manual-off restoration preserves power and clamps brightness");
        System.out.println("Ambient warning gate checks passed");
    }
}
