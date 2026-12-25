package com.aerodrive.headunit;

final class VehicleSpeedReading {
    static final int RAISE_VW_MQB_ALL_LOW_PROFILE = 160;
    static final int SPEED_SIGNAL_CODE = 1031;

    // This profile's parser already converts the 0.01 km/h CAN value to integer km/h.
    static Integer kmh(int profile, int updateCode, int value) {
        if (profile != RAISE_VW_MQB_ALL_LOW_PROFILE || updateCode != SPEED_SIGNAL_CODE ||
                value < 0 || value > 350) return null;
        return value;
    }
}
