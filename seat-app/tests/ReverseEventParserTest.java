package com.aerodrive.headunit;

public class ReverseEventParserTest {
    public static void main(String[] args) {
        check("on", "E/chip: onUEvent {GPIO_NAME=car-reverse, GPIO_STATE=on}");
        check("off", "E/chip: onUEvent {GPIO_STATE=over, GPIO_NAME=car-reverse}");
        check(null, "E/chip: {GPIO_NAME=car-reverse, GPIO_STATE=unknown}");
        check(null, "E/chip: {GPIO_NAME=other, GPIO_STATE=on}");
        check(null, "E/chip: {GPIO_NAME=car-reverse-other, GPIO_STATE=on}");
        System.out.println("Reverse event parsing checks passed");
    }

    private static void check(String expected, String line) {
        String actual = ReverseEventParser.parse(line);
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("Unexpected event: " + actual);
        }
    }
}
