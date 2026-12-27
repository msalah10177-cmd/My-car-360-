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
            assertRedCount(image, 849, 531, 856, 590, 70, Integer.MAX_VALUE, "left gear knob accent");
            assertRedCount(image, 865, 531, 873, 590, 70, Integer.MAX_VALUE, "right gear knob accent");
            assertRedCount(image, 849, 606, 872, 719, 700, Integer.MAX_VALUE, "gear stitching");
        }
        BufferedImage split = load("ambient-split-interior.png");
        assertRedCount(split, 95, 640, 137, 680, 0, 10, "split left grip");
        assertRedCount(split, 880, 640, 930, 680, 0, 10, "split right grip");
        assertRedCount(split, 460, 606, 600, 681, 0, 10, "split headunit display");
        assertRedCount(split, 521, 765, 528, 807, 40, Integer.MAX_VALUE, "split left gear knob accent");
        assertRedCount(split, 533, 765, 540, 807, 40, Integer.MAX_VALUE, "split right gear knob accent");
        assertRedCount(split, 509, 817, 555, 899, 300, Integer.MAX_VALUE, "split gear stitching");
        System.out.println("Ambient artwork checks passed");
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
