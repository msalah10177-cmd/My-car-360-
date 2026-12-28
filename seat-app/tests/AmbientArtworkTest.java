package com.aerodrive.headunit;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class AmbientArtworkTest {
    public static void main(String[] args) throws Exception {
        for (String name : new String[] {"ambient-base.png", "ambient-base-day.png"}) {
            BufferedImage image = load(name);
            assertRedCount(image, 235, 375, 295, 418, 0, 10, "door grip");
            assertRedCount(image, 1375, 375, 1435, 418, 0, 10, "door grip");
            assertRedCount(image, 417, 295, 439, 316, 0, 10, "left dashboard highlight");
            assertDarkPixel(image, 315, 310, 65, "removed short dashboard highlight");
            assertRedCount(image, 849, 531, 856, 590, 70, Integer.MAX_VALUE, "left gear knob accent");
            assertRedCount(image, 865, 531, 873, 590, 70, Integer.MAX_VALUE, "right gear knob accent");
            assertRedCount(image, 849, 606, 872, 719, 700, Integer.MAX_VALUE, "gear stitching");
        }
        for (String name : new String[] {"ambient-split-interior.png", "ambient-split-interior-day.png"}) {
            BufferedImage split = load(name);
            assertDarkPixel(split, 5, 607, 65, "removed split door highlight");
            assertDarkPixel(split, 30, 592, 65, "removed split door highlight");
            assertDarkPixel(split, 60, 574, 65, "removed split door highlight");
            assertRedCount(split, 35, 680, 120, 742, 30, Integer.MAX_VALUE, "split window switches");
            assertRedCount(split, 730, 810, 780, 910, 100, Integer.MAX_VALUE, "split gear stitching");
        }
        System.out.println("Ambient artwork checks passed");
    }

    private static void assertDarkPixel(BufferedImage image, int x, int y, int maximum, String description) {
        int rgb = image.getRGB(x, y);
        int brightness = (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3;
        if (brightness > maximum) throw new AssertionError(description + ": brightness " + brightness);
    }

    private static BufferedImage load(String name) throws Exception {
        BufferedImage image = ImageIO.read(new File("app/src/main/assets", name));
        if (image == null) throw new AssertionError("Invalid image: " + name);
        return image;
    }

    private static void assertRedCount(BufferedImage image, int left, int top, int right, int bottom,
                                       int minimum, int maximum, String description) {
        int count = 0;
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                int rgb = image.getRGB(x, y);
                int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                if (r > 50 && r > g * 1.6 && r > b * 1.4) count++;
            }
        }
        if (count < minimum || count > maximum)
            throw new AssertionError(description + ": unexpected red pixel count " + count);
    }
}
