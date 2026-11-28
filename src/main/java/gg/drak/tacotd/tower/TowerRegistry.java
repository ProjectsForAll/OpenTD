package gg.drak.tacotd.tower;

import gg.drak.tacotd.TacoTD;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Every tower, one file each under {@code plugins/TacoTD/towers/}; the file name is the tower's
 * id. The default towers bundled in the jar are written there only when the folder does not
 * exist yet, so edited or deleted towers stay that way.
 */
public final class TowerRegistry {
    /** The towers shipped in the jar, in shop order. */
    private static final String[] DEFAULTS = {
            "pebble", "pebble-2", "sniper", "sniper-2", "cannon", "cannon-2",
            "frost", "venom", "skyhunter", "breaker"
    };

    private final TacoTD plugin;
    private final Map<String, TowerType> towers = new LinkedHashMap<>();

    public TowerRegistry(TacoTD plugin) {
        this.plugin = plugin;
    }

    public File root() {
        return new File(plugin.getDataFolder(), "towers");
    }

    public void load() {
        File folder = root();
        if (!folder.isDirectory()) {
            for (String id : DEFAULTS) {
                plugin.saveResource("towers/" + id + ".yml", false);
            }
        }
        towers.clear();
        // Defaults keep their shop order; any other towers follow by name.
        List<File> files = new ArrayList<>();
        for (String id : DEFAULTS) {
            File file = new File(folder, id + ".yml");
            if (file.isFile()) {
                files.add(file);
            }
        }
        File[] all = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (all != null) {
            java.util.Arrays.sort(all);
            for (File file : all) {
                if (!files.contains(file)) {
                    files.add(file);
                }
            }
        }
        for (File file : files) {
            String id = file.getName().substring(0, file.getName().length() - 4).toLowerCase(Locale.ROOT);
            try {
                TowerType tower = TowerType.read(id, YamlConfiguration.loadConfiguration(file));
                if (tower == null) {
                    plugin.logWarning("Skipping towers/" + file.getName() + ": it has no 'tower' section.");
                } else {
                    towers.put(id, tower);
                }
            } catch (RuntimeException exception) {
                plugin.logSevere("Could not load tower " + file.getName(), exception);
            }
        }
        for (TowerType tower : towers.values()) {
            if (tower.hasUpgrade() && !towers.containsKey(tower.getUpgradeTo())) {
                plugin.logWarning("Tower " + tower.getId() + " upgrades to unknown tower " + tower.getUpgradeTo() + ".");
            }
        }
    }

    public TowerType get(String id) {
        return id == null ? null : towers.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<TowerType> all() {
        return Collections.unmodifiableCollection(towers.values());
    }

    /** Towers sold in the shop, in order. */
    public List<TowerType> buyable() {
        List<TowerType> out = new ArrayList<>();
        for (TowerType tower : towers.values()) {
            if (tower.isBuyable()) {
                out.add(tower);
            }
        }
        return out;
    }
}
