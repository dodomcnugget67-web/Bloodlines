package de.bloodlines;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

import java.util.UUID;

public final class Msg {
    private Msg() {
    }

    public static final Component PREFIX = Component.text("[Bloodlines] ", NamedTextColor.GOLD);

    public static void info(CommandSender s, String text) {
        s.sendMessage(PREFIX.append(Component.text(text, NamedTextColor.GRAY)));
    }

    public static void ok(CommandSender s, String text) {
        s.sendMessage(PREFIX.append(Component.text(text, NamedTextColor.GREEN)));
    }

    public static void err(CommandSender s, String text) {
        s.sendMessage(PREFIX.append(Component.text(text, NamedTextColor.RED)));
    }

    public static void raw(CommandSender s, Component c) {
        s.sendMessage(c);
    }

    /** Dauer in ms als "3h 12m" formatieren. */
    public static String duration(long ms) {
        if (ms < 0) ms = 0;
        long totalMin = (ms + 59_999) / 60_000;
        long h = totalMin / 60;
        long m = totalMin % 60;
        if (h > 0) return h + "h " + m + "m";
        return m + "m";
    }

    public static UUID uuid(String s) {
        if (s == null) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static String colorName(NamedTextColor c) {
        String k = NamedTextColor.NAMES.key(c);
        return k == null ? "white" : k;
    }

    public static NamedTextColor color(String name) {
        if (name == null) return NamedTextColor.WHITE;
        NamedTextColor c = NamedTextColor.NAMES.value(name.toLowerCase());
        return c == null ? NamedTextColor.WHITE : c;
    }
}
