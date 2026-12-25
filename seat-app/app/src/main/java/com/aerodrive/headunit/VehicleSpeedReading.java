package com.aerodrive.headunit;

final class VehicleSpeedReading {
    static final int RAISE_VW_MQB_ALL_LOW_PROFILE = 160;
    static final int RAISE_VW_PQ_LOW_PROFILE = 51;
    static final int SPEED_SIGNAL_CODE = 1031;
    static final int PQ_SPEED_SIGNAL_CODE = 109;

    static Double kmh(int profile, int updateCode, int value) {
        if (profile == RAISE_VW_PQ_LOW_PROFILE && updateCode == PQ_SPEED_SIGNAL_CODE &&
                value > 0 && value <= 35000) return value / 100.0;
        if (profile == RAISE_VW_MQB_ALL_LOW_PROFILE && updateCode == SPEED_SIGNAL_CODE &&
                value >= 0 && value <= 350) return (double) value;
        return null;
    }
}
