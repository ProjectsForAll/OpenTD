package gg.drak.opentd.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.experimental.UtilityClass;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * MiniMessage text helpers. Every player-facing string in OpenTD (messages, menu items,
 * mode names) is MiniMessage, with placeholders written as {@code {name}}.
 */
@UtilityClass
public class Text {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final String NORMAL = "abcdefghijklmnopqrstuvwxyz";
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀѕᴛᴜᴠᴡxʏᴢ";

    public static Component mm(String input) {
        return input == null || input.isEmpty() ? Component.empty() : MINI.deserialize(input);
    }

    /** A component for item names and lore, which the client renders italic unless told otherwise. */
    public static Component item(String input) {
        return mm(input).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static List<Component> items(List<String> lines) {
        List<Component> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            out.add(item(line));
        }
        return out;
    }

    /**
     * Replaces {@code {key}} tokens with values given as alternating key/value pairs. Values
     * are escaped, so a player name can never inject MiniMessage tags.
     */
    public static String apply(String template, Object... placeholders) {
        if (template == null) {
            return "";
        }
        String out = template;
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            Object value = placeholders[i + 1];
            String text = value instanceof Raw ? ((Raw) value).text() : MINI.escapeTags(String.valueOf(value));
            out = out.replace("{" + placeholders[i] + "}", text);
        }
        return out;
    }

    public static String plain(Component component) {
        return component == null ? "" : PlainTextComponentSerializer.plainText().serialize(component);
    }

    public static String strip(String miniMessage) {
        return plain(mm(miniMessage));
    }

    /** Converts latin letters to the small-caps alphabet used for menu titles. */
    public static String smallCaps(String input) {
        StringBuilder out = new StringBuilder(input.length());
        for (char ch : input.toLowerCase(Locale.ROOT).toCharArray()) {
            int index = NORMAL.indexOf(ch);
            out.append(index >= 0 ? SMALL.charAt(index) : ch);
        }
        return out.toString();
    }

    /** "NETHERITE_SWORD" to "Netherite Sword". */
    public static String pretty(String constant) {
        StringBuilder out = new StringBuilder();
        for (String word : constant.toLowerCase(Locale.ROOT).split("[_\\-]")) {
            if (word.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    /** A placeholder value already in MiniMessage form, inserted without escaping. */
    @lombok.Value
    @lombok.experimental.Accessors(fluent = true)
    public static final class Raw {
        private final String text;
    }

    public static Raw raw(String miniMessage) {
        return new Raw(miniMessage);
    }
}
