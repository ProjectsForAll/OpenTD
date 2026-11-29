package gg.drak.opentd.gui;

import gg.drak.opentd.util.Text;
import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

/**
 * Menu item construction. Names are bold capitals in the button's colour; lore is white
 * and never italic.
 */
@UtilityClass
public class Buttons {
    public static ItemStack make(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material == null || material.isAir() ? Material.STONE : material);
        stack.editMeta(meta -> {
            meta.displayName(Text.item(name));
            meta.lore(Text.items(lore));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        });
        return stack;
    }

    public static ItemStack make(Material material, String name, String... lore) {
        return make(material, name, List.of(lore));
    }

    /** {@code <color><bold>TEXT</bold></color>}, with {@code text} upper-cased. */
    public static String title(String color, String text) {
        return color + "<bold>" + text.toUpperCase(java.util.Locale.ROOT) + "</bold>";
    }

    /** A {@code label: value} lore line, the label in the button's colour. */
    public static String line(String color, String label, Object value) {
        return color + label + "<white>: " + value;
    }

    /** Upper-cases the visible text of a MiniMessage string, leaving tags untouched. */
    public static String upper(String miniMessage) {
        StringBuilder out = new StringBuilder(miniMessage.length());
        boolean inTag = false;
        for (char ch : miniMessage.toCharArray()) {
            if (ch == '<') {
                inTag = true;
            } else if (ch == '>') {
                inTag = false;
            }
            out.append(inTag ? ch : Character.toUpperCase(ch));
        }
        return out.toString();
    }

    public static List<String> lore(String... lines) {
        return new ArrayList<>(List.of(lines));
    }

    /** An existing item with a lore section appended, for showing kit items in menus. */
    public static ItemStack withLore(ItemStack base, List<String> extra) {
        ItemStack stack = base.clone();
        stack.editMeta(meta -> {
            List<net.kyori.adventure.text.Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.addAll(Text.items(extra));
            meta.lore(lore);
        });
        return stack;
    }

    public static ItemStack previousPage(int page) {
        return make(Material.ARROW, title("<green>", "Previous Page"), "<white>Go to page " + page);
    }

    public static ItemStack nextPage(int page) {
        return make(Material.ARROW, title("<green>", "Next Page"), "<white>Go to page " + page);
    }

    public static ItemStack back() {
        return make(Material.ARROW, title("<green>", "Back"), "<white>Return to the previous menu");
    }

    public static ItemStack close() {
        return make(Material.BARRIER, title("<red>", "Close"), "<white>Close this menu");
    }
}
