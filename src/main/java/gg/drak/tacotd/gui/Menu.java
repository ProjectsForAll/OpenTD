package gg.drak.tacotd.gui;

import gg.drak.tacotd.TacoTD;
import gg.drak.tacotd.util.Text;
import host.plas.bou.gui.CornerColor;
import host.plas.bou.gui.GuiLayout;
import host.plas.bou.gui.GuiType;
import host.plas.bou.gui.InventorySheet;
import host.plas.bou.gui.screens.ScreenInstance;
import host.plas.bou.scheduling.TaskManager;
import java.util.function.Consumer;
import mc.obliviate.inventory.Icon;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * A chest menu for one player, built on BOU's {@link ScreenInstance}.
 *
 * <p>Subclasses place buttons in {@link #draw()}, which runs before every open and
 * {@link #refresh()}, so a menu always shows current data. Each draw starts from BOU's
 * shell ({@link GuiLayout#createShell}): a black border with coloured corners. The title
 * is an Adventure component because BOU's own title path cuts legacy strings at 32
 * characters. BOU cancels clicks inside the menu and blocks placing items into it.
 */
public abstract class Menu extends ScreenInstance {
    protected final TacoTD plugin = TacoTD.getInstance();
    private final Component title;
    private final CornerColor corners;

    /**
     * @param title plain text, shown in small caps
     * @param color a MiniMessage colour tag such as {@code <gold>}, also used for the corners
     */
    protected Menu(Player player, String title, String color, int rows) {
        super(player, new Type(), InventorySheet.empty(Math.max(1, Math.min(6, rows)) * 9), true);
        this.title = Text.mm(color + Text.smallCaps(title));
        this.corners = corners(color);
    }

    /** The pane colour nearest a named MiniMessage colour tag such as {@code <gold>}. */
    private static CornerColor corners(String colorTag) {
        NamedTextColor named = NamedTextColor.NAMES.value(colorTag.replace("<", "").replace(">", "").trim());
        return named == null ? CornerColor.YELLOW : CornerColor.closestTo(named.red(), named.green(), named.blue());
    }

    /** Places this menu's buttons. Runs on the main thread before each open and refresh. */
    protected abstract void draw();

    public int size() {
        return getInventorySheet().getSize();
    }

    public int rows() {
        return size() / 9;
    }

    public void set(int slot, ItemStack item) {
        set(slot, item, null);
    }

    public void set(int slot, ItemStack item, Click click) {
        if (slot < 0 || slot >= size() || item == null) {
            return;
        }
        Icon icon = new Icon(item);
        if (click != null) {
            icon.onClick(event -> {
                try {
                    click.accept(event);
                } catch (Throwable throwable) {
                    plugin.logSevere("Menu click failed in " + getClass().getSimpleName(), throwable);
                }
            });
        }
        getInventorySheet().setIcon(slot, icon);
    }

    private void drawShell() {
        ItemStack[] shell = GuiLayout.createShell(size(), corners);
        for (int slot = 0; slot < shell.length; slot++) {
            if (shell[slot] != null) {
                ItemStack pane = shell[slot];
                pane.editMeta(meta -> meta.setHideTooltip(true));
                set(slot, pane);
            }
        }
    }

    @Override
    public void open() {
        if (!Bukkit.isPrimaryThread()) {
            TaskManager.runTask(getPlayer(), this::open);
            return;
        }
        getInventorySheet().setAllEmpty();
        drawShell();
        draw();
        super.open();
    }

    /** Re-runs {@link #draw()} into the already-open inventory. */
    public void refresh() {
        if (!Bukkit.isPrimaryThread()) {
            TaskManager.runTask(getPlayer(), this::refresh);
            return;
        }
        getInventorySheet().setAllEmpty();
        drawShell();
        draw();
        getItems().clear();
        build(getInventorySheet());
    }

    @Override
    protected Inventory createInventory(InventoryHolder holder, int size, String ignored) {
        return Bukkit.createInventory(holder, size, title);
    }

    /**
     * Closes the menu on the next tick, then runs {@code then}. Closing an inventory from
     * inside its own click event is unsafe, so menu actions that leave the menu go through here.
     */
    public void closeThen(Runnable then) {
        Player player = getPlayer();
        gg.drak.tacotd.util.Tasks.later(() -> {
            if (player.isOnline()) {
                player.closeInventory();
                if (then != null) {
                    then.run();
                }
            }
        }, 1L);
    }

    /** The inner 7-wide area of a bordered menu, excluding the top and bottom rows. */
    public static int[] innerSlots(int rows) {
        int[] slots = new int[Math.max(0, rows - 2) * 7];
        int i = 0;
        for (int row = 1; row < rows - 1; row++) {
            for (int col = 1; col <= 7; col++) {
                slots[i++] = row * 9 + col;
            }
        }
        return slots;
    }

    /** The bottom row's middle slot. */
    public int bottomCentre() {
        return size() - 5;
    }

    @FunctionalInterface
    public interface Click extends Consumer<InventoryClickEvent> {
        static Click of(Runnable runnable) {
            return event -> runnable.run();
        }

        static boolean right(InventoryClickEvent event) {
            return event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT;
        }
    }

    /** BOU identifies screens by type; TacoTD menus only need the title. */
    private static final class Type implements GuiType {
        @Override
        public String name() {
            return "TACOTD";
        }

        @Override
        public String getTitle() {
            return "";
        }

        @Override
        public String toString() {
            return name();
        }
    }
}
