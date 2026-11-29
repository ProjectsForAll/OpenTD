package gg.drak.opentd.arena;

import gg.drak.opentd.OpenTD;
import gg.drak.opentd.edit.EditTools;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * The rules of an arena instance, and its clicks. Players in a game cannot place or break
 * blocks, get hungry, take damage, gain potion effects, trample blocks or catch fire. Enemies
 * take no vanilla damage (towers deal OpenTD's own), never burn and change no blocks. Right
 * clicking a pad or tower opens its menu; the hotbar items start waves, toggle auto-start,
 * show the towers and leave.
 */
public final class ArenaListener implements Listener {
    /** Interaction entities can report one press twice; later clicks inside this window are dropped. */
    private static final long CLICK_GAP_MILLIS = 200L;

    private final OpenTD plugin;
    private final Map<UUID, Long> lastClick = new ConcurrentHashMap<>();

    public ArenaListener(OpenTD plugin) {
        this.plugin = plugin;
    }

    private boolean playing(Entity entity) {
        return entity instanceof Player && plugin.getArenas().isPlaying((Player) entity);
    }

    private boolean debounce(Player player) {
        long now = System.currentTimeMillis();
        Long last = lastClick.put(player.getUniqueId(), now);
        return last != null && now - last < CLICK_GAP_MILLIS;
    }

    // ---- blocks -------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW)
    public void onPlace(BlockPlaceEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBreak(BlockBreakEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** Whether {@code location} lies in a running game; edit sessions keep vanilla block behaviour. */
    private boolean inGame(org.bukkit.Location location) {
        if (!plugin.getTdWorld().contains(location.getWorld())) {
            return false;
        }
        for (ArenaInstance game : plugin.getArenas().all()) {
            if (game.contains(location)) {
                return true;
            }
        }
        return false;
    }

    /** Mobs and falling blocks change nothing in a game's map. */
    @EventHandler(priority = EventPriority.LOW)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (!(event.getEntity() instanceof Player) && inGame(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    /** Mobs trampling farmland or turtle eggs. */
    @EventHandler(priority = EventPriority.LOW)
    public void onEntityInteract(EntityInteractEvent event) {
        if (inGame(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    /** Enemies stay what they are: a drowning zombie or frozen skeleton would leave its path untracked. */
    @EventHandler(priority = EventPriority.LOW)
    public void onTransform(org.bukkit.event.entity.EntityTransformEvent event) {
        if (ArenaService.isEnemy(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    // ---- the player's body --------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW)
    public void onFood(FoodLevelChangeEvent event) {
        if (playing(event.getEntity())) {
            event.setCancelled(true);
            event.getEntity().setFoodLevel(20);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        if (playing(entity) || ArenaService.isEnemy(entity) || ArenaService.isGamePart(entity)) {
            event.setCancelled(true);
            if (entity instanceof Player) {
                entity.setFireTicks(0);
            }
        }
    }

    /** Left clicking a pad or tower hits its hitbox; nothing should come of it. */
    @EventHandler(priority = EventPriority.LOW)
    public void onHit(EntityDamageByEntityEvent event) {
        if (playing(event.getDamager()) && (ArenaService.isEnemy(event.getEntity()) || ArenaService.isGamePart(event.getEntity()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPotion(EntityPotionEffectEvent event) {
        if (!playing(event.getEntity())) {
            return;
        }
        EntityPotionEffectEvent.Action action = event.getAction();
        if (action == EntityPotionEffectEvent.Action.ADDED || action == EntityPotionEffectEvent.Action.CHANGED) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onCombust(EntityCombustEvent event) {
        Entity entity = event.getEntity();
        if (playing(entity) || ArenaService.isEnemy(entity) || ArenaService.isGamePart(entity)) {
            event.setCancelled(true);
            entity.setFireTicks(0);
        }
    }

    /** Enemies never go after anyone; they only walk their path. */
    @EventHandler(priority = EventPriority.LOW)
    public void onTarget(EntityTargetEvent event) {
        if (ArenaService.isEnemy(event.getEntity()) || ArenaService.isGamePart(event.getEntity())) {
            if (event.getReason() != EntityTargetEvent.TargetReason.CUSTOM) {
                event.setCancelled(true);
            }
        }
    }

    // ---- clicks -------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getArenas().isPlaying(player)) {
            return;
        }
        if (event.getAction() == Action.PHYSICAL) {
            // Trampling farmland, turtle eggs and the like.
            event.setCancelled(true);
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) {
            event.setCancelled(true);
            return;
        }
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            // Doors, chests, buttons and the like in the map stay as built.
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            // A tower's own blocks open its menu, before any held hotbar item acts.
            Integer tower = plugin.getArenas().towerAt(player, event.getClickedBlock());
            if (tower != null) {
                event.setCancelled(true);
                if (!debounce(player)) {
                    new TowerMenu(player, tower).open();
                }
                return;
            }
        }
        String tool = EditTools.tool(event.getItem());
        if (tool == null) {
            return;
        }
        event.setCancelled(true);
        if (debounce(player)) {
            return;
        }
        switch (tool) {
            case ArenaItems.START:
                plugin.getArenas().startWave(player);
                break;
            case ArenaItems.AUTO:
                plugin.getArenas().toggleAutoStart(player);
                break;
            case ArenaItems.GUIDE:
                new TowerShopMenu(player, -1).open();
                break;
            case ArenaItems.LEAVE:
                plugin.getArenas().leave(player, true);
                break;
            default:
                break;
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getArenas().isPlaying(player)) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND || debounce(player)) {
            return;
        }
        plugin.getArenas().clicked(player, event.getRightClicked());
    }

    // ---- the hotbar ---------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW)
    public void onDrop(PlayerDropItemEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (playing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** The hotbar stays put; menus handle their own clicks. */
    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        if (!playing(event.getWhoClicked())) {
            return;
        }
        if (event.getClickedInventory() == event.getWhoClicked().getInventory()
                || event.getHotbarButton() >= 0 || event.isShiftClick()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrag(InventoryDragEvent event) {
        if (playing(event.getWhoClicked()) && event.getOldCursor().getType() != Material.AIR) {
            event.setCancelled(true);
        }
    }
}
