package com.aerodrive.headunit;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ReverseEventParser {
    private static final Pattern NAME = Pattern.compile("(?:^|[\\s,{])GPIO_NAME=car-reverse(?:[\\s,}]|$)");
    private static final Pattern STATE = Pattern.compile("(?:^|[\\s,{])GPIO_STATE=(on|over)(?:[\\s,}]|$)");

    static String parse(String line) {
        if (!NAME.matcher(line).find()) return null;
        Matcher match = STATE.matcher(line);
        if (!match.find()) return null;
        return match.group(1).equals("on") ? "on" : "off";
    }

    private ReverseEventParser() {}
}
