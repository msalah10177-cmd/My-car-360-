package com.aerodrive.headunit;

final class OilServiceReading {
    static boolean valid(int raw) {
        int status = raw >>> 24;
        int unit = (raw >>> 16) & 255;
        return (status == 1 || status == 2) && (unit == 0 || unit == 1);
    }
}
