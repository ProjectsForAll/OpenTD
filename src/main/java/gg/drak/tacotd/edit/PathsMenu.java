package gg.drak.tacotd.edit;

import gg.drak.tacotd.gui.Buttons;
import gg.drak.tacotd.gui.Menu;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** The paths of the edited map: click one to work on it, right click to delete it. */
public final class PathsMenu extends Menu {
    public PathsMenu(Player player) {
        super(player, "Paths", "<yellow>", 6);
    }

    @Override
    protected void draw() {
        EditInstance session = plugin.getEditor().session(getPlayer());
        if (session == null) {
            return;
        }
        Player player = getPlayer();
        int[] slots = innerSlots(rows());
        List<EditInstance.EditPath> paths = new ArrayList<>(session.getPaths().values());
        for (int i = 0; i < paths.size() && i < slots.length; i++) {
            EditInstance.EditPath path = paths.get(i);
            boolean current = path.getId().equals(session.getCurrentPath());
            set(slots[i], Buttons.make(current ? Material.GLOWSTONE_DUST : Material.STRING,
                    Buttons.title(current ? "<green>" : "<yellow>", path.getId()),
                    Buttons.line("<yellow>", "Entrances", path.getEntrances().size()),
                    Buttons.line("<yellow>", "Points", path.getPoints().size()),
                    Buttons.line("<yellow>", "Exits", path.getExits().size()),
                    "",
                    current ? "<green>Current path" : "<white>Click: <yellow>work on this path",
                    "<white>Shift + right click: <red>delete it"),
                    event -> {
                        if (event.isShiftClick() && Click.right(event)) {
                            plugin.getEditor().deletePath(player, path.getId());
                        } else {
                            plugin.getEditor().selectPath(player, path.getId());
                        }
                        refresh();
                    });
        }
        set(size() - 7, Buttons.make(Material.LAVA_BUCKET, Buttons.title("<red>", "Clear Points"),
                "<white>Click: <red>remove every point of " + session.getCurrentPath(),
                "<gray>Its entrances and exits stay."),
                Click.of(() -> {
                    plugin.getEditor().clearPoints(player);
                    refresh();
                }));
        set(size() - 3, Buttons.make(Material.LIME_DYE, Buttons.title("<green>", "New Path"),
                "<white>Click: <green>type <white>/td admin path <id>"),
                Click.of(() -> closeThen(() -> plugin.getMessages().send(player, "edit.path-hint"))));
        set(bottomCentre(), Buttons.back(), Click.of(() -> new EditMenu(player).open()));
    }
}
