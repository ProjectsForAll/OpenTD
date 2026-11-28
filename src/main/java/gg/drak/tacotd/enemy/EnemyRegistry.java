package gg.drak.tacotd.enemy;

import gg.drak.tacotd.TacoTD;
import java.io.File;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** Every enemy in {@code enemies.yml}, which is written from the jar's copy when missing. */
public final class EnemyRegistry {
    private final TacoTD plugin;
    private final Map<String, EnemyType> enemies = new LinkedHashMap<>();

    public EnemyRegistry(TacoTD plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "enemies.yml");
        if (!file.isFile()) {
            plugin.saveResource("enemies.yml", false);
        }
        enemies.clear();
        ConfigurationSection root = YamlConfiguration.loadConfiguration(file).getConfigurationSection("enemies");
        if (root == null) {
            plugin.logWarning("enemies.yml has no 'enemies' section; no waves can spawn anything.");
            return;
        }
        double flyHeight = plugin.getMainConfig().flyHeight();
        for (String id : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(id);
            if (section == null) {
                continue;
            }
            try {
                enemies.put(id.toLowerCase(Locale.ROOT), EnemyType.read(id.toLowerCase(Locale.ROOT), section, flyHeight));
            } catch (RuntimeException exception) {
                plugin.logSevere("Could not load enemy " + id, exception);
            }
        }
        for (EnemyType enemy : enemies.values()) {
            for (String child : enemy.getChildren().keySet()) {
                if (!enemies.containsKey(child)) {
                    plugin.logWarning("Enemy " + enemy.getId() + " spawns unknown enemy " + child + " on death.");
                }
            }
        }
    }

    public EnemyType get(String id) {
        return id == null ? null : enemies.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<EnemyType> all() {
        return Collections.unmodifiableCollection(enemies.values());
    }
}
