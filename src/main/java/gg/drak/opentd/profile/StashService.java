package gg.drak.opentd.profile;

import gg.drak.opentd.OpenTD;
import gg.drak.opentd.edit.EditTools;
import gg.drak.opentd.util.Items;
import gg.drak.opentd.util.Locations;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

/**
 * What a player had before entering an instance, kept in {@code stashes/<uuid>.yml} until they
 * leave it, so a crash or restart mid-game never strands anyone: on their next join they get it
 * back (see {@link gg.drak.opentd.instance.InstanceListener}).
 *
 * <p>Games and edit sessions both replace the inventory (with the game's hotbar or the editor's
 * tools), so both take a <b>full</b> stash: where to send the player back, their game mode,
 * inventory, ender chest, health, food, experience, effects and flight. A <b>return</b> stash
 * holds only the location and game mode.
 *
 * <p>Stashes are written before the player is touched and are never overwritten: a player who
 * already has one keeps the older, real one. A stash is deleted only after it was restored.
 */
public final class StashService {
    private final OpenTD plugin;

    public StashService(OpenTD plugin) {
        this.plugin = plugin;
    }

    private File folder() {
        return new File(plugin.getDataFolder(), "stashes");
    }

    private File file(Player player) {
        return new File(folder(), player.getUniqueId() + ".yml");
    }

    public boolean has(Player player) {
        return file(player).isFile();
    }

    /** Saves where {@code player} is and their game mode. Returns false when it could not be written. */
    public boolean stashReturn(Player player) {
        return write(player, false);
    }

    /** Saves everything about {@code player} a game or edit session changes. Returns false when it could not be written. */
    public boolean stashFull(Player player) {
        return write(player, true);
    }

    private boolean write(Player player, boolean full) {
        if (has(player)) {
            return true;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("kind", full ? "full" : "return");
        yaml.set("name", player.getName());
        yaml.set("location", Locations.write(player.getLocation()));
        yaml.set("game-mode", player.getGameMode().name());
        if (full) {
            yaml.set("inventory", Items.encode(player.getInventory().getContents()));
            yaml.set("ender-chest", Items.encode(player.getEnderChest().getContents()));
            yaml.set("health", player.getHealth());
            yaml.set("food", player.getFoodLevel());
            yaml.set("saturation", player.getSaturation());
            yaml.set("level", player.getLevel());
            yaml.set("exp", player.getExp());
            yaml.set("fire", player.getFireTicks());
            yaml.set("allow-flight", player.getAllowFlight());
            yaml.set("flying", player.isFlying());
            yaml.set("effects", new ArrayList<>(player.getActivePotionEffects()));
        }
        try {
            File target = file(player);
            if (!folder().isDirectory() && !folder().mkdirs()) {
                throw new IOException("Could not create " + folder());
            }
            yaml.save(target);
            return true;
        } catch (IOException exception) {
            plugin.logSevere("Could not save the stash of " + player.getName(), exception);
            return false;
        }
    }

    /**
     * Gives {@code player} back their stash and deletes it: they are teleported to where they
     * were (or the main spawn when that world is gone) and, for a full stash, get their inventory and
     * state back. Returns false when there was no stash.
     */
    public boolean restore(Player player) {
        File target = file(player);
        if (!target.isFile()) {
            return false;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(target);
        boolean full = "full".equals(yaml.getString("kind"));
        if (full) {
            player.getInventory().setContents(Items.decode(yaml.getString("inventory"), player.getInventory().getSize()));
            player.getEnderChest().setContents(Items.decode(yaml.getString("ender-chest"), player.getEnderChest().getSize()));
            player.setItemOnCursor(null);
            for (PotionEffect effect : player.getActivePotionEffects()) {
                player.removePotionEffect(effect.getType());
            }
            List<?> effects = yaml.getList("effects");
            if (effects != null) {
                for (Object effect : effects) {
                    if (effect instanceof PotionEffect) {
                        player.addPotionEffect((PotionEffect) effect);
                    }
                }
            }
            AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
            double cap = maxHealth == null ? 20D : maxHealth.getValue();
            player.setHealth(Math.max(0.5, Math.min(cap, yaml.getDouble("health", cap))));
            player.setFoodLevel(yaml.getInt("food", 20));
            player.setSaturation((float) yaml.getDouble("saturation", 5D));
            player.setLevel(yaml.getInt("level", 0));
            player.setExp((float) yaml.getDouble("exp", 0D));
            player.setFireTicks(yaml.getInt("fire", 0));
        }
        EditTools.strip(player);
        GameMode mode;
        try {
            mode = GameMode.valueOf(yaml.getString("game-mode", "SURVIVAL").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            mode = GameMode.SURVIVAL;
        }
        player.setGameMode(mode);
        if (full) {
            player.setAllowFlight(yaml.getBoolean("allow-flight", false) || mode == GameMode.CREATIVE);
            player.setFlying(yaml.getBoolean("flying", false) && player.getAllowFlight());
        }
        Location back = Locations.read(yaml.getString("location"));
        if (back == null || plugin.getTdWorld().contains(back.getWorld())) {
            back = plugin.getMainSpawn().location();
        }
        player.setFallDistance(0F);
        player.teleport(back);
        if (!target.delete()) {
            plugin.logWarning("Could not delete the restored stash " + target);
        }
        return true;
    }

    /** Restores every listed player that has a stash. For plugin shutdown. */
    public void restoreAll(Collection<? extends Player> players) {
        for (Player player : players) {
            try {
                restore(player);
            } catch (Throwable throwable) {
                plugin.logSevere("Could not restore the stash of " + player.getName(), throwable);
            }
        }
    }
}
