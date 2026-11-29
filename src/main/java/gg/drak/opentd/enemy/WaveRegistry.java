package gg.drak.opentd.enemy;

import gg.drak.opentd.OpenTD;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Every wave set in {@code waves.yml}, which is written from the jar's copy when missing:
 *
 * <pre>
 * sets:
 *   default:
 *     endless: false
 *     endless-health-step: 0.15
 *     waves:
 *       1:
 *         bonus: 100
 *         groups:
 *           - "grunt x10 every 900ms"
 * </pre>
 *
 * Waves are numbered by their key and played in number order.
 */
public final class WaveRegistry {
    private final OpenTD plugin;
    private final Map<String, WaveSet> sets = new TreeMap<>();

    public WaveRegistry(OpenTD plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "waves.yml");
        if (!file.isFile()) {
            plugin.saveResource("waves.yml", false);
        }
        sets.clear();
        ConfigurationSection root = YamlConfiguration.loadConfiguration(file).getConfigurationSection("sets");
        if (root == null) {
            plugin.logWarning("waves.yml has no 'sets' section; no map can be played.");
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection set = root.getConfigurationSection(id);
            if (set == null) {
                continue;
            }
            Map<Integer, Wave> numbered = new TreeMap<>();
            ConfigurationSection waves = set.getConfigurationSection("waves");
            if (waves != null) {
                for (String key : waves.getKeys(false)) {
                    int number;
                    try {
                        number = Integer.parseInt(key.trim());
                    } catch (NumberFormatException exception) {
                        plugin.logWarning("waves.yml " + id + ": wave key " + key + " is not a number; skipped.");
                        continue;
                    }
                    List<Wave.Group> groups = new ArrayList<>();
                    for (String line : waves.getStringList(key + ".groups")) {
                        Wave.Group group = Wave.Group.parse(line);
                        if (group == null) {
                            plugin.logWarning("waves.yml " + id + " wave " + key + ": cannot read group '" + line + "'.");
                        } else if (plugin.getEnemies().get(group.enemy()) == null) {
                            plugin.logWarning("waves.yml " + id + " wave " + key + ": unknown enemy " + group.enemy() + ".");
                        } else {
                            groups.add(group);
                        }
                    }
                    numbered.put(number, new Wave(groups, Math.max(0, waves.getInt(key + ".bonus", 100))));
                }
            }
            sets.put(id.toLowerCase(Locale.ROOT), new WaveSet(id.toLowerCase(Locale.ROOT), new ArrayList<>(numbered.values()),
                    set.getBoolean("endless", false), Math.max(0D, set.getDouble("endless-health-step", 0.15))));
        }
    }

    public WaveSet get(String id) {
        return id == null ? null : sets.get(id.toLowerCase(Locale.ROOT));
    }

    public List<String> ids() {
        return new ArrayList<>(sets.keySet());
    }
}
