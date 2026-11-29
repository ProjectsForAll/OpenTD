package gg.drak.opentd.arena;

import gg.drak.opentd.edit.EditTools;
import gg.drak.opentd.gui.Buttons;
import java.util.List;
import lombok.experimental.UtilityClass;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** The hotbar of a player in a game, tagged like the editor's tools so it never leaves the game. */
@UtilityClass
public class ArenaItems {
    public static final String GUIDE = "game-guide";
    public static final String START = "game-start";
    public static final String AUTO = "game-auto";
    public static final String LEAVE = "game-leave";

    public static ItemStack guide() {
        return EditTools.tagged(Material.EMERALD, GUIDE, Buttons.title("<green>", "Towers"), List.of(
                "<white>Click: <green>see every tower",
                "",
                "<gray>Right click a glowing pad to build,",
                "<gray>or a tower to upgrade or sell it."));
    }

    public static ItemStack start() {
        return EditTools.tagged(Material.LIME_DYE, START, Buttons.title("<green>", "Start Wave"), List.of(
                "<white>Click: <green>send the next wave"));
    }

    public static ItemStack auto(boolean on) {
        return EditTools.tagged(on ? Material.CLOCK : Material.GRAY_DYE, AUTO,
                Buttons.title(on ? "<gold>" : "<gray>", "Auto Start: " + (on ? "On" : "Off")), List.of(
                        "<white>Click: <gold>toggle sending waves",
                        "<gold>one after another"));
    }

    public static ItemStack leave() {
        return EditTools.tagged(Material.BARRIER, LEAVE, Buttons.title("<red>", "Leave Game"), List.of(
                "<white>Click: <red>leave this game"));
    }

    public static void give(Player player, boolean autoStart) {
        PlayerInventory inventory = player.getInventory();
        inventory.clear();
        inventory.setItem(0, guide());
        inventory.setItem(4, start());
        inventory.setItem(6, auto(autoStart));
        inventory.setItem(8, leave());
        inventory.setHeldItemSlot(4);
        player.updateInventory();
    }
}
