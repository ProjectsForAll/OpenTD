package gg.drak.opentd.arena;

import gg.drak.opentd.gui.Buttons;
import gg.drak.opentd.gui.Menu;
import gg.drak.opentd.tower.TowerType;
import gg.drak.opentd.util.Text;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** One built tower: its stats, upgrading, targeting and selling. */
public final class TowerMenu extends Menu {
    private final int spot;

    public TowerMenu(Player player, int spot) {
        super(player, "Tower", "<gold>", 3);
        this.spot = spot;
    }

    @Override
    protected void draw() {
        ArenaInstance game = plugin.getArenas().gameOf(getPlayer());
        PlacedTower tower = game == null ? null : game.getTowers().get(spot);
        if (tower == null) {
            return;
        }
        Player player = getPlayer();
        TowerType type = tower.getType();

        set(10, Buttons.make(type.getIcon(), type.getName(), TowerInfo.lore(type)));

        if (type.hasUpgrade()) {
            TowerType next = plugin.getTowers().get(type.getUpgradeTo());
            if (next != null) {
                List<String> lore = TowerInfo.lore(next);
                lore.add("");
                lore.add(game.getMoney() >= type.getUpgradeCost()
                        ? "<white>Click: <green>upgrade for <white>$" + type.getUpgradeCost()
                        : "<red>Costs <white>$" + type.getUpgradeCost() + "</white>; you have <white>$" + game.getMoney());
                set(12, Buttons.make(Material.EXPERIENCE_BOTTLE,
                        Text.apply("<green><bold>UPGRADE:</bold> {name}", "name", Text.raw(next.getName())), lore),
                        Click.of(() -> {
                            plugin.getArenas().upgrade(player, spot);
                            refresh();
                        }));
            }
        } else {
            set(12, Buttons.make(Material.GRAY_DYE, Buttons.title("<gray>", "Fully Upgraded")));
        }

        set(14, Buttons.make(Material.SPYGLASS, Buttons.title("<aqua>", "Targeting"),
                Buttons.line("<aqua>", "Now", Text.pretty(tower.getPriority().name())),
                "",
                "<white>Click: <aqua>switch to " + Text.pretty(tower.getPriority().next().name())),
                Click.of(() -> {
                    plugin.getArenas().cyclePriority(player, spot);
                    refresh();
                }));

        set(16, Buttons.make(Material.GOLD_NUGGET, Buttons.title("<red>", "Sell"),
                Buttons.line("<red>", "Refund", "$" + plugin.getArenas().sellPrice(tower)),
                "",
                "<white>Click: <red>sell this tower"),
                Click.of(() -> {
                    plugin.getArenas().sell(player, spot);
                    closeThen(null);
                }));

        set(4, Buttons.make(Material.GOLD_INGOT, Buttons.title("<gold>", "Money"),
                Buttons.line("<gold>", "Money", "$" + game.getMoney())));
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }
}
