package com.aerodrive.headunit;

final class PqVehicleReading {
    static Integer rpm(int value) {
        return value > 0 && value <= 10000 ? value : null;
    }

    static Double outsideTempC(int value) {
        if (value <= 0 || value >= 65535) return null;
        double result = (value >= 32768 ? value - 65536 : value) / 10.0;
        return result >= -50 && result <= 80 ? result : null;
    }

    static Double batteryV(int value) {
        return value >= 800 && value <= 1800 ? value / 100.0 : null;
    }

    static Integer fuelLitres(int value) {
        return value > 0 && value < 255 ? value : null;
    }
}
