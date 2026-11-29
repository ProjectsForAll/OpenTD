package gg.drak.tacotd.instance;

import gg.drak.tacotd.TacoTD;
import gg.drak.tacotd.arena.ArenaInstance;
import gg.drak.tacotd.edit.EditInstance;
import gg.drak.tacotd.util.Tasks;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Players in instances: quitting and rejoining, respawning, and keeping players and editors
 * inside their instance.
 */
public final class InstanceListener implements Listener {
    private final TacoTD plugin;

    public InstanceListener(TacoTD plugin) {
        this.plugin = plugin;
    }

    /** The instance {@code player} is in and moving around in, or null. */
    private Instance instanceOf(Player player) {
        ArenaInstance game = plugin.getArenas().gameOf(player);
        if (game != null) {
            return game.getState() == ArenaInstance.State.LOADING ? null : game;
        }
        EditInstance session = plugin.getEditor().session(player);
        return session == null || session.isLoading() ? null : session;
    }

    /** Players and editors only leave their instance through TacoTD. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (plugin.getPassage().isAllowed(player)) {
            return;
        }
        Instance instance = instanceOf(player);
        Location to = event.getTo();
        if (instance != null && (to == null || !instance.contains(to))) {
            event.setCancelled(true);
        }
    }

    /**
     * Nobody walks or flies out of their instance's area; the instances beside it are other
     * games. A player in a game who falls below the map goes back to the spawn.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedBlock()) {
            return;
        }
        Player player = event.getPlayer();
        Instance instance = instanceOf(player);
        Location to = event.getTo();
        if (instance == null || instance.contains(to)) {
            return;
        }
        if (instance instanceof ArenaInstance && (to.getBlockY() < instance.getOriginY() - 16 || !instance.contains(event.getFrom()))) {
            event.setTo(((ArenaInstance) instance).spawnLocation());
            player.setFallDistance(0F);
            player.setVelocity(new org.bukkit.util.Vector());
            return;
        }
        event.setCancelled(true);
    }

    /** Falling out of the void below a game puts the player back at its spawn. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        ArenaInstance game = plugin.getArenas().gameOf(player);
        if (game != null && game.getState() != ArenaInstance.State.LOADING) {
            event.setRespawnLocation(game.spawnLocation());
            return;
        }
        EditInstance session = plugin.getEditor().session(player);
        if (session != null && !session.isLoading()) {
            event.setRespawnLocation(session.viewpoint(plugin.getMainConfig().editHeight()));
            return;
        }
        if (plugin.getTdWorld().contains(event.getRespawnLocation().getWorld()) || plugin.getStashes().has(player)) {
            event.setRespawnLocation(plugin.getMainSpawn().location());
            Tasks.later(() -> {
                if (player.isOnline()) {
                    plugin.getStashes().restore(player);
                }
            }, 1L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        plugin.getArenas().leave(player, false);
        plugin.getEditor().quit(player);
        plugin.getParties().quit(player);
    }

    /**
     * A player who joins with a stash was in an instance when they quit, the server stopped or it
     * crashed: they get back what they had. Anyone else found in the TacoTD world goes to the
     * main spawn.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Tasks.later(() -> {
            if (!player.isOnline() || plugin.getArenas().isPlaying(player) || plugin.getEditor().isEditing(player)) {
                return;
            }
            plugin.getPassage().allow(player);
            try {
                player.resetPlayerTime();
                if (!plugin.getStashes().restore(player) && plugin.getTdWorld().contains(player.getWorld())) {
                    player.teleport(plugin.getMainSpawn().location());
                }
            } finally {
                plugin.getPassage().done(player);
            }
        }, 1L);
    }
}
