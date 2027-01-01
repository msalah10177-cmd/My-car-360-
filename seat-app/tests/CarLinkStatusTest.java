package com.aerodrive.headunit;

public class CarLinkStatusTest {
    public static void main(String[] args) {
        CarLinkStatus status = new CarLinkStatus();
        check(!status.showWallpaper(-1), "unknown status leaves CarLink visible");
        check(!status.showWallpaper(0), "one waiting sample does not hide CarLink");
        check(status.showWallpaper(0), "two waiting samples show the wallpaper");
        status.reveal();
        check(!status.showWallpaper(0), "manual reveal remains open while waiting");
        check(!status.showWallpaper(1), "CarPlay is visible");
        check(!status.showWallpaper(0), "a brief zero does not hide CarPlay");
        check(status.showWallpaper(0), "disconnect returns to wallpaper");
        check(!status.showWallpaper(2), "Android Auto is visible");
        check(!status.showWallpaper(0), "waiting is debounced");
        check(!status.showWallpaper(-1), "read failure leaves CarLink visible");
        check(!status.showWallpaper(0), "read failure resets the debounce");
        System.out.println("CarLink status checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
