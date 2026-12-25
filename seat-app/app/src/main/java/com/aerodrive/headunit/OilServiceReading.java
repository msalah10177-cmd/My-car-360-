package com.aerodrive.headunit;

final class OilServiceReading {
    // Profiles routed to the Golf maintenance screen in the bundled vehicle-settings APK.
    static boolean supportsRefresh(int profile) {
        switch (profile) {
            case 17:
            case 160:
            case 131232:
            case 589841:
            case 1310880:
            case 2818065:
            case 2949280:
            case 3342496:
                return true;
            default:
                return false;
        }
    }

    static boolean valid(int raw) {
        int status = raw >>> 24;
        int unit = (raw >>> 16) & 255;
        return (status == 1 || status == 2) && (unit == 0 || unit == 1);
    }
}
