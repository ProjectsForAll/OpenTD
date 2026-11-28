package gg.drak.tacotd.edit;

import gg.drak.tacotd.gui.Buttons;
import java.util.List;
import lombok.experimental.UtilityClass;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;

/**
 * The editor's items, told apart by persistent data rather than name or material: the bounds
 * wand, the spawn, path, entrance and exit setters, the "Place Placement Block" spawner and the
 * editor menu.
 *
 * <p>Arena hotbar items carry the same {@link #TOOL_KEY}, so {@link #strip} removes both: none of
 * them belong outside the instance that handed them out.
 */
@UtilityClass
public class EditTools {
    public static final NamespacedKey TOOL_KEY = new NamespacedKey("tacotd", "tool");
    /** On the display entities that mark placement spots in an edit instance. */
    public static final NamespacedKey MARKER_KEY = new NamespacedKey("tacotd", "edit-marker");

    public static final String WAND = "wand";
    public static final String SPAWN = "spawn";
    public static final String PATH = "path";
    public static final String ENTRANCE = "entrance";
    public static final String EXIT = "exit";
    public static final String PLACEMENT = "placement";
    public static final String MENU = "menu";

    public static final int WAND_SLOT = 0;
    public static final int SPAWN_SLOT = 1;
    public static final int PATH_SLOT = 2;
    public static final int ENTRANCE_SLOT = 3;
    public static final int EXIT_SLOT = 4;
    public static final int PLACEMENT_SLOT = 5;
    public static final int MENU_SLOT = 8;

    /** The tool id of {@code item}, or null when it is none of TacoTD's items. */
    public static String tool(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(TOOL_KEY, PersistentDataType.STRING);
    }

    public static boolean isTool(ItemStack item) {
        return tool(item) != null;
    }

    /** A menu-style item tagged as TacoTD tool {@code id}. */
    public static ItemStack tagged(Material material, String id, String name, List<String> lore) {
        ItemStack stack = Buttons.make(material, name, lore);
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(TOOL_KEY, PersistentDataType.STRING, id));
        return stack;
    }

    public static ItemStack wand() {
        return tagged(Material.GOLDEN_AXE, WAND, Buttons.title("<gold>", "Bounds Wand"), List.of(
                "<white>Left click a block: <gold>position 1",
                "<white>Right click a block: <gold>position 2",
                "",
                "<gray>Set the selection as the map bounds",
                "<gray>from the editor menu"));
    }

    public static ItemStack spawnSetter() {
        return tagged(Material.TOTEM_OF_UNDYING, SPAWN, Buttons.title("<green>", "Player Spawn"), List.of(
                "<white>Right click: <green>set the player spawn here",
                "<white>Left click: <green>teleport to it",
                "",
                "<gray>Where players appear in a game"));
    }

    public static ItemStack pathTool() {
        return tagged(Material.BLAZE_ROD, PATH, Buttons.title("<yellow>", "Path Points"), List.of(
                "<white>Right click a block: <yellow>add a point on top of it",
                "<white>Left click: <yellow>remove the last point",
                "<white>Sneak + right click: <yellow>switch to the next path",
                "",
                "<gray>Points go on the current path, in order.",
                "<gray>Enemies walk entrance, points, exit."));
    }

    public static ItemStack entranceTool() {
        return tagged(Material.LIME_DYE, ENTRANCE, Buttons.title("<green>", "Enemy Entrance"), List.of(
                "<white>Right click a block: <green>add an entrance on top of it",
                "<white>Left click near one: <green>remove it",
                "",
                "<gray>Bound to the current path.",
                "<gray>A path may have several."));
    }

    public static ItemStack exitTool() {
        return tagged(Material.RED_DYE, EXIT, Buttons.title("<red>", "Enemy Exit"), List.of(
                "<white>Right click a block: <red>add an exit on top of it",
                "<white>Left click near one: <red>remove it",
                "",
                "<gray>Bound to the current path. Enemies",
                "<gray>leave by the exit nearest its last point."));
    }

    /** The spawner block that records tower placement spots instead of being placed. */
    public static ItemStack placementBlock() {
        return tagged(Material.SPAWNER, PLACEMENT, Buttons.title("<aqua>", "Place Placement Block"), List.of(
                "<white>Place: <aqua>mark a spot a tower can stand on",
                "<white>Left click near one: <aqua>remove it",
                "",
                "<gray>Placement blocks are virtual: no real",
                "<gray>block is placed. A tower's structure",
                "<gray>starts at the marked block."));
    }

    public static ItemStack menu() {
        return tagged(Material.NETHER_STAR, MENU, Buttons.title("<light_purple>", "Map Editor"), List.of(
                "<white>Click: <light_purple>open the editor menu",
                "<gray>Bounds, paths, save and exit"));
    }

    /** Puts the editor's tools in their slots, moving whatever was there to a free slot. */
    public static void giveAll(Player player) {
        PlayerInventory inventory = player.getInventory();
        place(inventory, WAND_SLOT, wand());
        place(inventory, SPAWN_SLOT, spawnSetter());
        place(inventory, PATH_SLOT, pathTool());
        place(inventory, ENTRANCE_SLOT, entranceTool());
        place(inventory, EXIT_SLOT, exitTool());
        place(inventory, PLACEMENT_SLOT, placementBlock());
        place(inventory, MENU_SLOT, menu());
        player.updateInventory();
    }

    /**
     * Takes every TacoTD tool (editor tools and arena hotbar items) out of {@code player}'s
     * inventory and cursor. Anything that hands a player their own inventory back strips them.
     */
    public static void strip(Player player) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        boolean changed = false;
        for (int i = 0; i < contents.length; i++) {
            if (isTool(contents[i])) {
                contents[i] = null;
                changed = true;
            }
        }
        if (changed) {
            inventory.setContents(contents);
        }
        if (isTool(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private static void place(PlayerInventory inventory, int slot, ItemStack item) {
        ItemStack existing = inventory.getItem(slot);
        inventory.setItem(slot, item);
        if (existing != null && !existing.getType().isAir() && !isTool(existing)) {
            inventory.addItem(existing);
        }
    }
}
