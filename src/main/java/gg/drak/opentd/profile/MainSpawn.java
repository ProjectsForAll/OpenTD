package gg.drak.opentd.profile;

import gg.drak.opentd.OpenTD;
import gg.drak.opentd.util.Locations;
import org.bukkit.Bukkit;
import org.bukkit.Location;

/**
 * The main spawn: where {@code /td spawn} sends players, and where they go when they
 * have nowhere else to return to.
 */
public final class MainSpawn {
    private final OpenTD plugin;

    public MainSpawn(OpenTD plugin) {
        this.plugin = plugin;
    }

    /** The configured main spawn, or the main world's spawn when it is unset or its world is gone. */
    public Location location() {
        Location configured = Locations.read(plugin.getMainConfig().mainSpawnLocation());
        if (configured != null && !plugin.getTdWorld().contains(configured.getWorld())) {
            return configured;
        }
        return Bukkit.getWorlds().get(0).getSpawnLocation();
    }

    public void set(Location location) {
        plugin.getMainConfig().setMainSpawnLocation(Locations.write(location));
    }
}