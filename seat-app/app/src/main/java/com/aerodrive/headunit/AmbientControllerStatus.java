package com.aerodrive.headunit;

import java.util.Locale;

final class AmbientControllerStatus {
    final int generation, mode, power, color1, color2, brightness1, brightness2;

    private AmbientControllerStatus(int[] b, int generation) {
        this.generation = generation;
        mode = b[1];
        power = b[3];
        color1 = (b[4] << 16) | (b[5] << 8) | b[6];
        color2 = (b[7] << 16) | (b[8] << 8) | b[9];
        brightness1 = b[10];
        brightness2 = b[11];
    }

    private AmbientControllerStatus(AmbientControllerStatus original, int color1, int color2) {
        generation = original.generation;
        mode = original.mode;
        power = original.power;
        this.color1 = color1 & 0xFFFFFF;
        this.color2 = color2 & 0xFFFFFF;
        brightness1 = original.brightness1;
        brightness2 = original.brightness2;
    }

    AmbientControllerStatus withColors(int color1, int color2) {
        return new AmbientControllerStatus(this, color1, color2);
    }

    static AmbientControllerStatus parse(String payload) {
        if (payload.length() < 30 || (payload.length() & 1) != 0 || !payload.matches("[0-9a-fA-F]+")) return null;
        int[] b = new int[payload.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = Integer.parseInt(payload.substring(i * 2, i * 2 + 2), 16);
        int gen = b[0] == 0x12 ? 0 : b[0] == 0x1f ? 1 : b[0] == 0x4e ? 2 : b[0] == 0x5a ? 3 : -1;
        if (gen < 0 || b[3] > 2 || b[1] > (gen == 0 ? 6 : 20) || b[10] > 10 || b[11] > 10) return null;
        return new AmbientControllerStatus(b, gen);
    }

    static String modeCommand(int generation, int mode) {
        return String.format(Locale.ROOT, generation == 0 ? "08%02X" : "04%02X", mode);
    }

    static int breathingMode(int generation) {
        return generation == 0 ? 2 : 3;
    }

    boolean matches(AmbientControllerStatus other) {
        return other != null && generation == other.generation && mode == other.mode && power == other.power &&
            color1 == other.color1 && color2 == other.color2 &&
            brightness1 == other.brightness1 && brightness2 == other.brightness2;
    }

    String[] restoreCommands() {
        return new String[] {
            "0700",
            String.format(Locale.ROOT, "10%06X", color1),
            String.format(Locale.ROOT, "09%06X", color2),
            String.format(Locale.ROOT, "0101%02X", brightness1),
            String.format(Locale.ROOT, "0102%02X", brightness2),
            modeCommand(generation, mode),
            String.format(Locale.ROOT, "07%02X", power)
        };
    }

    String serialize() {
        return String.format(Locale.ROOT, "%02X%02X00%02X%06X%06X%02X%02X000000",
            generation == 0 ? 0x12 : generation == 1 ? 0x1f : generation == 2 ? 0x4e : 0x5a,
            mode, power, color1, color2, brightness1, brightness2);
    }
}
