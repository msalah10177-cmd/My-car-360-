package com.aerodrive.headunit;

public class ArtworkColorTest {
    public static void main(String[] args) {
        int red = 0xffe62020;
        if (ArtworkColor.dominant(new int[] {0xff111111, red, red, 0xffe72121}) != red) {
            throw new AssertionError("Expected dominant red");
        }
        if (ArtworkColor.dominant(new int[] {0x00112233, 0xff1020e0}) != 0xff1020e0) {
            throw new AssertionError("Transparent pixels must be ignored");
        }
        try {
            ArtworkColor.dominant(new int[] {0x00112233});
            throw new AssertionError("Transparent artwork must be rejected");
        } catch (IllegalArgumentException expected) {
            // No usable artwork.
        }
        System.out.println("Artwork color checks passed");
    }
}
