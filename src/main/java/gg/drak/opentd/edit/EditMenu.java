package gg.drak.opentd.edit;

import gg.drak.opentd.gui.Buttons;
import gg.drak.opentd.gui.Menu;
import gg.drak.opentd.util.Cuboid;
import gg.drak.opentd.util.Text;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** The map editor menu: bounds, paths, name and description, placement blocks, save and exit. */
public final class EditMenu extends Menu {
    public EditMenu(Player player) {
        super(player, "Map Editor", "<light_purple>", 5);
    }

    @Override
    protected void draw() {
        EditInstance session = plugin.getEditor().session(getPlayer());
        if (session == null) {
            return;
        }
        Player player = getPlayer();

        Cuboid bounds = session.getBounds();
        List<String> boundsLore = new ArrayList<>();
        boundsLore.add(bounds == null ? "<gray>No bounds set yet."
                : Buttons.line("<gold>", "Size", bounds.sizeX() + " x " + bounds.sizeY() + " x " + bounds.sizeZ()));
        boundsLore.add("");
        boundsLore.add("<white>Click: <gold>use the wand selection");
        set(10, Buttons.make(Material.GOLDEN_AXE, Buttons.title("<gold>", "Set Bounds"), boundsLore),
                Click.of(() -> {
                    plugin.getEditor().setBounds(player);
                    refresh();
                }));

        EditInstance.EditPath path = session.getPaths().get(session.getCurrentPath());
        set(12, Buttons.make(Material.BLAZE_ROD, Buttons.title("<yellow>", "Paths"),
                Buttons.line("<yellow>", "Current", session.getCurrentPath()),
                Buttons.line("<yellow>", "Paths", session.getPaths().size()),
                Buttons.line("<yellow>", "Entrances", path == null ? 0 : path.getEntrances().size()),
                Buttons.line("<yellow>", "Points", path == null ? 0 : path.getPoints().size()),
                Buttons.line("<yellow>", "Exits", path == null ? 0 : path.getExits().size()),
                "",
                "<white>Click: <yellow>choose, add or delete paths"),
                Click.of(() -> new PathsMenu(player).open()));

        set(14, Buttons.make(Material.NAME_TAG, Buttons.title("<aqua>", "Name"),
                Buttons.line("<aqua>", "Now", session.getName()),
                "",
                "<white>Click: <aqua>type <white>/td admin name <text>"),
                Click.of(() -> closeThen(() -> plugin.getMessages().send(player, "edit.name-hint"))));

        set(16, Buttons.make(Material.WRITABLE_BOOK, Buttons.title("<aqua>", "Description"),
                Buttons.line("<aqua>", "Now", session.getDescription().isEmpty() ? "<gray>none" : session.getDescription()),
                "",
                "<white>Click: <aqua>type <white>/td admin description <text>"),
                Click.of(() -> closeThen(() -> plugin.getMessages().send(player, "edit.description-hint"))));

        set(20, Buttons.make(Material.SPAWNER, Buttons.title("<aqua>", "Place Placement Block"),
                Buttons.line("<aqua>", "Placed", session.getPlacements().size()),
                "",
                "<white>Click: <aqua>get another placement block"),
                Click.of(() -> player.getInventory().addItem(EditTools.placementBlock())));

        set(22, Buttons.make(Material.CHEST, Buttons.title("<gold>", "Tools"),
                "<white>Click: <gold>get every editor tool back"),
                Click.of(() -> EditTools.giveAll(player)));

        set(24, Buttons.make(Material.CLOCK, Buttons.title("<yellow>", "Map Settings"),
                Buttons.line("<yellow>", "Time", session.getMap().getVisibleTime()),
                Buttons.line("<yellow>", "Lives", session.getMap().getLives()),
                Buttons.line("<yellow>", "Money", session.getMap().getStartingMoney()),
                Buttons.line("<yellow>", "Waves", session.getMap().getWaveSet()),
                Buttons.line("<yellow>", "Max players", session.getMap().getMaxPlayers()),
                "",
                "<gray>Change with <white>/td admin set " + session.getMap().getId() + " <setting> <value>"));

        set(38, Buttons.make(Material.LIME_CONCRETE, Buttons.title("<green>", "Save"),
                "<white>Click: <green>save and keep editing"),
                Click.of(() -> closeThen(() -> plugin.getEditor().save(player, false))));
        set(40, Buttons.make(Material.EMERALD_BLOCK, Buttons.title("<green>", "Save & Exit"),
                "<white>Click: <green>save, then leave"),
                Click.of(() -> closeThen(() -> plugin.getEditor().save(player, true))));
        set(42, Buttons.make(Material.RED_CONCRETE, Buttons.title("<red>", "Exit"),
                session.isDirty() ? "<yellow>Unsaved changes are lost." : "<gray>Nothing unsaved.",
                "<white>Click: <red>leave without saving"),
                Click.of(() -> closeThen(() -> plugin.getEditor().exit(player))));

        set(4, Buttons.make(Material.MAP, Text.apply("<light_purple><bold>{id}</bold>", "id", session.getMap().getId()),
                session.isDirty() ? "<yellow>Unsaved changes" : "<green>Saved"));
    }
}
