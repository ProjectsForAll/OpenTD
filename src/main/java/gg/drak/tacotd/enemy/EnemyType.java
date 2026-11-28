package gg.drak.tacotd.enemy;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;

/**
 * One kind of enemy, an entry under {@code enemies} in {@code enemies.yml}:
 *
 * <pre>
 * grunt:
 *   name: "&lt;green&gt;Grunt"     # MiniMessage
 *   entity: ZOMBIE            # any living entity type
 *   health: 20
 *   speed: 2.0                # blocks per second along the path
 *   reward: 5                 # money when killed
 *   damage: 1                 # lives lost when it reaches an exit
 *   movement: GROUND          # GROUND or AIR
 *   fly-height: 3.0           # AIR only: blocks above the path
 *   type: FLESH               # matched by a tower buff's 'type'
 *   modifiers: [BOSS]         # matched by a tower buff's 'modifier' and by BOSS/NON_BOSS towers
 *   scale: 1.0                # entity size
 *   children: {runner: 2}     # spawned where it dies
 * </pre>
 */
@Getter
public final class EnemyType {
    private final String id;
    private final String name;
    private final EntityType entity;
    private final double health;
    private final double speed;
    private final int reward;
    private final int damage;
    private final boolean air;
    private final double flyHeight;
    private final String type;
    private final Set<String> modifiers;
    private final double scale;
    /** Enemy id to how many of it appear where this one dies. */
    private final Map<String, Integer> children;

    private EnemyType(String id, ConfigurationSection s, double defaultFlyHeight) {
        this.id = id;
        this.name = s.getString("name", id);
        EntityType parsed = null;
        try {
            parsed = EntityType.valueOf(s.getString("entity", "ZOMBIE").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            // Falls back to a zombie below.
        }
        Class<?> entityClass = parsed == null ? null : parsed.getEntityClass();
        this.entity = entityClass != null && LivingEntity.class.isAssignableFrom(entityClass) && parsed.isSpawnable()
                ? parsed : EntityType.ZOMBIE;
        this.health = Math.max(1D, s.getDouble("health", 20D));
        this.speed = Math.max(0.1, s.getDouble("speed", 2D));
        this.reward = Math.max(0, s.getInt("reward", 5));
        this.damage = Math.max(0, s.getInt("damage", 1));
        this.air = "AIR".equalsIgnoreCase(s.getString("movement", "GROUND").trim());
        this.flyHeight = s.getDouble("fly-height", defaultFlyHeight);
        this.type = s.getString("type", "FLESH").trim().toUpperCase(Locale.ROOT);
        Set<String> mods = new LinkedHashSet<>();
        for (String modifier : s.getStringList("modifiers")) {
            mods.add(modifier.trim().toUpperCase(Locale.ROOT));
        }
        this.modifiers = Collections.unmodifiableSet(mods);
        this.scale = Math.max(0.1, Math.min(8D, s.getDouble("scale", 1D)));
        Map<String, Integer> spawned = new LinkedHashMap<>();
        ConfigurationSection childSection = s.getConfigurationSection("children");
        if (childSection != null) {
            for (String child : childSection.getKeys(false)) {
                int count = childSection.getInt(child, 0);
                if (count > 0) {
                    spawned.put(child.toLowerCase(Locale.ROOT), count);
                }
            }
        }
        this.children = Collections.unmodifiableMap(spawned);
    }

    public static EnemyType read(String id, ConfigurationSection section, double defaultFlyHeight) {
        return new EnemyType(id, section, defaultFlyHeight);
    }

    public boolean hasModifier(String modifier) {
        return modifier != null && modifiers.contains(modifier.trim().toUpperCase(Locale.ROOT));
    }

    public boolean isBoss() {
        return hasModifier("BOSS");
    }
}
