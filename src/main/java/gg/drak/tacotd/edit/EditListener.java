package gg.drak.tacotd.edit;

import gg.drak.tacotd.TacoTD;
import gg.drak.tacotd.config.Messages;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * The editor's tools, and the limits on an editor in creative: they build only inside their
 * edit instance, drop nothing, and keep the tools in their own inventory. Teleporting out of
 * the instance is blocked in {@link gg.drak.tacotd.instance.InstanceListener}.
 */
public final class EditListener implements Listener {
    /** A right click on a block can be followed by a right click on air for the same press. */
    private static final long AIR_AFTER_BLOCK_MILLIS = 150L;
    /** How close a placement spot must be to the player's aim to be removed by a left click. */
    private static final double REMOVE_REACH = 2.5;

    private final TacoTD plugin;
    private final Map<UUID, Long> lastBlockClick = new ConcurrentHashMap<>();

    public EditListener(TacoTD plugin) {
        this.plugin = plugin;
    }

    private EditService service() {
        return plugin.getEditor();
    }

    private Messages messages() {
        return plugin.getMessages();
    }

    /** Every chunk loaded in an edit area may get blocks, so it is cleared when the session ends. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        if (plugin.getTdWorld().contains(event.getWorld())) {
            service().chunkLoaded(event.getChunk());
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() == Action.PHYSICAL) {
            return;
        }
        Player player = event.getPlayer();
        EditInstance session = service().session(player);
        if (session == null || session.isLoading()) {
            return;
        }
        ItemStack item = event.getItem();
        String tool = EditTools.tool(item);
        Block block = event.getClickedBlock();
        if (echo(player, event.getAction())) {
            if (tool != null && !tool.equals(EditTools.PLACEMENT)) {
                event.setCancelled(true);
            }
            return;
        }
        if (tool == null) {
            if (block != null && !session.contains(block.getLocation())) {
                event.setCancelled(true);
                messages().actionBar(player, "edit.outside");
            }
            return;
        }
        boolean left = event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK;
        boolean onBlock = event.getAction() == Action.RIGHT_CLICK_BLOCK && block != null;
        switch (tool) {
            case EditTools.WAND:
                event.setCancelled(true);
                if (block != null && (left || onBlock)
                        && !service().setCorner(player, left, block.getLocation())) {
                    messages().actionBar(player, "edit.corner-outside");
                }
                break;
            case EditTools.SPAWN:
                event.setCancelled(true);
                if (left) {
                    service().teleport(player, session.getSpawn());
                } else {
                    service().setSpawn(player, player.getLocation());
                }
                break;
            case EditTools.PATH:
                event.setCancelled(true);
                if (left) {
                    service().removeLastPoint(player);
                } else if (player.isSneaking()) {
                    service().nextPath(player);
                } else if (onBlock) {
                    service().addPoint(player, block.getLocation());
                }
                break;
            case EditTools.ENTRANCE:
            case EditTools.EXIT:
                event.setCancelled(true);
                boolean entrance = tool.equals(EditTools.ENTRANCE);
                if (left) {
                    service().removeEnd(player, aim(player, block), entrance);
                } else if (onBlock) {
                    service().addEnd(player, block.getLocation(), entrance);
                }
                break;
            case EditTools.MENU:
                event.setCancelled(true);
                new EditMenu(player).open();
                break;
            case EditTools.PLACEMENT:
                if (left) {
                    event.setCancelled(true);
                    EditInstance.Placement placement = session.nearestPlacement(aim(player, block), REMOVE_REACH);
                    if (placement == null) {
                        messages().actionBar(player, "edit.placement-none-near");
                    } else {
                        service().removePlacement(player, placement);
                    }
                }
                // A right click on a block goes on to BlockPlaceEvent, which records the spot.
                break;
            default:
                break;
        }
    }

    /** The clicked block's centre, or a point two blocks ahead of the player's eyes. */
    private static Location aim(Player player, Block block) {
        return block != null ? block.getLocation().add(0.5, 1.0, 0.5)
                : player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(2));
    }

    /** Whether this is the right click on air that echoes a right click on a block just handled. */
    private boolean echo(Player player, Action action) {
        long now = System.currentTimeMillis();
        if (action == Action.RIGHT_CLICK_BLOCK) {
            lastBlockClick.put(player.getUniqueId(), now);
            return false;
        }
        Long last = lastBlockClick.get(player.getUniqueId());
        return action == Action.RIGHT_CLICK_AIR && last != null && now - last < AIR_AFTER_BLOCK_MILLIS;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        EditInstance session = service().session(player);
        if (session == null) {
            return;
        }
        if (EditTools.PLACEMENT.equals(EditTools.tool(event.getItemInHand()))) {
            // Placement blocks are virtual: the spot is recorded and no block appears.
            event.setCancelled(true);
            service().addPlacement(player, event.getBlockPlaced().getLocation());
            return;
        }
        if (EditTools.isTool(event.getItemInHand()) || !session.contains(event.getBlockPlaced().getLocation())) {
            event.setCancelled(true);
            messages().actionBar(player, "edit.outside");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        EditInstance session = service().session(player);
        if (session == null) {
            return;
        }
        // Creative breaks a block on any left click, which the tools use for their own actions.
        if (EditTools.isTool(player.getInventory().getItemInMainHand()) || !session.contains(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (service().isEditing(event.getPlayer())) {
            event.setCancelled(true);
            messages().actionBar(event.getPlayer(), "edit.drop-blocked");
        }
    }

    /** Keeps the tools in the editor's own inventory. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player) || !service().isEditing((Player) event.getWhoClicked())) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        boolean ownOnly = top.getType() == InventoryType.CRAFTING || top.getType() == InventoryType.CREATIVE;
        if (ownOnly) {
            return;
        }
        boolean tool = EditTools.isTool(event.getCurrentItem()) || EditTools.isTool(event.getCursor());
        if (event.getHotbarButton() >= 0) {
            tool = tool || EditTools.isTool(event.getWhoClicked().getInventory().getItem(event.getHotbarButton()));
        }
        if (tool) {
            event.setCancelled(true);
            messages().actionBar(event.getWhoClicked(), "edit.tool-locked");
        }
    }
}
