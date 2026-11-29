package gg.drak.opentd.arena;

import gg.drak.opentd.gui.Buttons;
import gg.drak.opentd.gui.Menu;
import gg.drak.opentd.tower.TowerType;
import java.util.List;
import org.bukkit.entity.Player;

/**
 * The towers for sale. Opened from an empty placement pad, clicking one builds it there; opened
 * from the hotbar ({@code spot < 0}) it only shows them.
 */
public final class TowerShopMenu extends Menu {
    private final int spot;

    public TowerShopMenu(Player player, int spot) {
        super(player, spot < 0 ? "Towers" : "Build a Tower", "<green>", 6);
        this.spot = spot;
    }

    @Override
    protected void draw() {
        ArenaInstance game = plugin.getArenas().gameOf(getPlayer());
        if (game == null) {
            return;
        }
        Player player = getPlayer();
        List<TowerType> towers = plugin.getTowers().buyable();
        int[] slots = innerSlots(rows());
        for (int i = 0; i < towers.size() && i < slots.length; i++) {
            TowerType tower = towers.get(i);
            boolean affordable = game.getMoney() >= tower.getCost();
            List<String> lore = TowerInfo.lore(tower);
            lore.add("");
            if (spot < 0) {
                lore.add("<gray>Right click a glowing pad to build.");
            } else {
                lore.add(affordable ? "<white>Click: <green>build for <white>$" + tower.getCost()
                        : "<red>Costs <white>$" + tower.getCost() + "</white>; you have <white>$" + game.getMoney());
            }
            set(slots[i], Buttons.make(tower.getIcon(), tower.getName(), lore), spot < 0 ? null : Click.of(() -> {
                if (game.getTowers().containsKey(spot)) {
                    closeThen(null);
                    return;
                }
                plugin.getArenas().buy(player, spot, tower);
                if (game.getTowers().containsKey(spot)) {
                    closeThen(null);
                }
            }));
        }
        set(4, Buttons.make(org.bukkit.Material.GOLD_INGOT, Buttons.title("<gold>", "Money"),
                Buttons.line("<gold>", "Money", "$" + game.getMoney()),
                Buttons.line("<gold>", "Lives", game.getLives())));
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }
}
