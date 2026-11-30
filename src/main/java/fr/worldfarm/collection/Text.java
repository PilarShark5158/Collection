package fr.worldfarm.collection;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public final class Text {
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private Text() {}

    public static Component c(String s) {
        return LEGACY.deserialize(s).decoration(TextDecoration.ITALIC, false);
    }

    public static String strip(String s) {
        return s.replaceAll("&#[0-9a-fA-F]{6}", "").replaceAll("&[0-9a-fk-orA-FK-OR]", "");
    }

    public static String bar(double ratio) {
        ratio = Math.max(0, Math.min(1, ratio));
        int total = 20;
        int filled = (int) Math.round(ratio * total);
        return "&a" + "|".repeat(filled) + "&8" + "|".repeat(total - filled)
                + " &7" + (int) Math.round(ratio * 100) + "%";
    }
}
