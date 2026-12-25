package com.aerodrive.headunit;

public class AmbientWarningGateTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        AmbientWarningGate gate = new AmbientWarningGate();
        gate.alarms(1);
        check(gate.hasPending(), "a new alarm is eligible without GPS");
        gate.markHandled();
        check(!gate.hasPending(), "an alarm only triggers once until it clears");
        gate.rearm();
        check(gate.hasPending(), "an interrupted warning can resume while the alarm persists");
        gate.markHandled();
        gate.alarms(3);
        check(gate.hasPending(), "a new warning can trigger separately");
        gate.markHandled();
        gate.alarms(2);
        gate.alarms(3);
        check(gate.hasPending(), "a cleared and re-triggered warning is new");
        gate.alarms(0);
        gate.rearm();
        check(!gate.hasAlarm() && !gate.hasPending(), "cleared warnings must stop");
        AmbientControllerStatus status = AmbientControllerStatus.parse("1F0300011122334455660506000000");
        check(status != null && status.generation == 1 && status.mode == 3, "decode modern controller status");
        check(AmbientControllerStatus.modeCommand(status.generation, 3).equals("0403"), "modern single breathing");
        check(AmbientControllerStatus.modeCommand(0, 2).equals("0802"), "legacy single breathing");
        String[] snapshot = status.restoreCommands();
        check(snapshot[0].equals("0700") && snapshot[1].equals("10112233") &&
            snapshot[2].equals("09445566") && snapshot[3].equals("010105") &&
            snapshot[4].equals("010206") && snapshot[5].equals("0403") && snapshot[6].equals("0701"),
            "restore controller mode and zones while lights are off");
        check(AmbientControllerStatus.parse(status.serialize()).restoreCommands()[2].equals(snapshot[2]),
            "persist controller state for reconnect");
        check(AmbientControllerStatus.parse("1F00") == null && AmbientControllerStatus.parse("NOT HEX") == null,
            "reject incomplete or malformed controller status");
        check(OilServiceReading.valid(16777266) && OilServiceReading.valid(1 << 24) &&
            !OilServiceReading.valid(0) && !OilServiceReading.valid((1 << 24) | (2 << 16)),
            "accept valid service and zero distance, reject uninitialized values");
        check(OilServiceReading.supportsRefresh(3342496) && OilServiceReading.supportsRefresh(160) &&
            OilServiceReading.supportsRefresh(2818065) && !OilServiceReading.supportsRefresh(0) &&
            !OilServiceReading.supportsRefresh(65696) && !OilServiceReading.supportsRefresh(51),
            "only selected Golf profiles can request maintenance data");
        check(VehicleSpeedReading.kmh(160, 1031, 0) == 0 &&
            VehicleSpeedReading.kmh(160, 1031, 120) == 120 &&
            VehicleSpeedReading.kmh(160, 1031, 351) == null &&
            VehicleSpeedReading.kmh(17, 1031, 50) == null &&
            VehicleSpeedReading.kmh(160, 109, 50) == null,
            "accept only bounded speed values from the Raise VW MQB ALL Low signal");
        check(VehicleSpeedReading.kmh(51, 109, 12345) == 123.45 &&
            VehicleSpeedReading.kmh(51, 109, 0) == null &&
            VehicleSpeedReading.kmh(51, 109, 65535) == null &&
            VehicleSpeedReading.kmh(51, 1031, 80) == null,
            "PQ speed uses the factory hundredths scaling only for its own profile");
        check(PqVehicleReading.rpm(850) == 850 && PqVehicleReading.rpm(0) == null && PqVehicleReading.rpm(65535) == null &&
            PqVehicleReading.outsideTempC(65511) == -2.5 && PqVehicleReading.outsideTempC(0) == null && PqVehicleReading.outsideTempC(65535) == null &&
            PqVehicleReading.batteryV(1235) == 12.35 && PqVehicleReading.batteryV(0) == null &&
            PqVehicleReading.fuelLitres(20) == 20 && PqVehicleReading.fuelLitres(255) == null,
            "PQ vehicle readings use bounded factory scaling and reject unavailable values");
        String[] restore = AmbientWarningGate.restoreCommands(0xFF123456, 7, true);
        check(restore[0].equals("0701") && restore[1].equals("020007") && restore[2].equals("06123456"),
                "restore power, saved brightness and color in order");
        String[] off = AmbientWarningGate.restoreCommands(0xFF00AA00, 99, false);
        check(off[0].equals("0700") && off[1].equals("02000A") && off[2].equals("0600AA00"),
                "recovery of an older off snapshot preserves power and clamps brightness");
        System.out.println("Ambient warning gate checks passed");
    }
}
