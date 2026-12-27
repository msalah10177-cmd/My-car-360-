package com.aerodrive.headunit;

public final class ArtworkColor {
    private ArtworkColor() {}

    public static int dominant(int[] pixels) {
        if (pixels.length == 0) throw new IllegalArgumentException("Artwork has no pixels");
        long[] scores = new long[512];
        long[] red = new long[512], green = new long[512], blue = new long[512], count = new long[512];
        for (int pixel : pixels) {
            if ((pixel >>> 24) < 128) continue;
            int r = (pixel >> 16) & 255, g = (pixel >> 8) & 255, b = pixel & 255;
            int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
            int bin = (r >> 5) * 64 + (g >> 5) * 8 + (b >> 5);
            scores[bin] += 1L + (max - min) * max;
            red[bin] += r;
            green[bin] += g;
            blue[bin] += b;
            count[bin]++;
        }
        int best = 0;
        for (int i = 1; i < scores.length; i++) if (scores[i] > scores[best]) best = i;
        if (count[best] == 0) throw new IllegalArgumentException("Artwork has no visible pixels");
        return 0xff000000 | ((int) (red[best] / count[best]) << 16)
            | ((int) (green[best] / count[best]) << 8) | (int) (blue[best] / count[best]);
    }
}
