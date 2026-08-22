package pl.hypecode.caseplugin.util;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.List;

public final class ChatUtil {
    public static final String PREFIX = color("&5&lHYPE&f&lCODE &8» &r");

    private ChatUtil() {}

    public static String color(String text) {
        if (text == null) return "";
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public static List<String> color(List<String> lines) {
        if (lines == null) return new ArrayList<>();
        List<String> colored = new ArrayList<>();
        for (String line : lines) {
            colored.add(color(line));
        }
        return colored;
    }

    public static String prefixed(String text) {
        return PREFIX + color(text);
    }
}
