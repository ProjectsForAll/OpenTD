package gg.drak.opentd.tower;

import gg.drak.opentd.enemy.EnemyType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import lombok.Getter;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/**
 * One kind of tower, read from {@code towers/<id>.yml}. The file's root key is {@code tower}:
 *
 * <pre>
 * tower:
 *   name: "&lt;gray&gt;Pebble Tower"     # MiniMessage
 *   description: ["Cheap single shots."]
 *   icon: COBBLESTONE                # menu item
 *   cost: 150
 *   buyable: true                    # false: only reachable as an upgrade
 *   structure:                       # block per height above the placement spot
 *     0: STONE
 *     1: COBBLESTONE
 *     2: TOWER_SHOOTER               # the head that shoots
 *   shooter:
 *     material: PLAYER_HEAD          # any head or skull
 *     texture: ""                    # base64 skin texture for PLAYER_HEAD
 *     owner: ""                      # or a player name whose skin to use
 *   targeting:
 *     range: 8.0                     # blocks, from the shooter
 *     cooldown: 1000                 # ms between shots
 *     priority: FIRST                # FIRST, LAST, STRONG, WEAK, CLOSE
 *   damage:
 *     hit-type: PURE_DAMAGE          # PURE_DAMAGE or SPLASH
 *     splash-radius: 2.5             # SPLASH only
 *     effect-type: ALL               # ALL, GROUND, AIR, BOSS, NON_BOSS
 *     pulse:
 *       enabled: false
 *       timing: {rate: 1000, total: 3000}
 *     amount: 10
 *     slow: {enabled: false, percent: 0.5, duration: 2000}
 *     buff:
 *       enabled: true
 *       type: STONE                  # enemy type matched, or ANY
 *       modifier: BOSS               # enemy modifier matched, or ANY
 *       percent: 1.50                # damage multiplier, 1.0 = 100%
 *   upgrade:
 *     to: ""                         # tower id this upgrades into
 *     cost: 0
 * </pre>
 */
@Getter
public final class TowerType {
    public static final String SHOOTER = "TOWER_SHOOTER";

    private final String id;
    private final String name;
    private final List<String> description;
    private final Material icon;
    private final int cost;
    private final boolean buyable;

    /** Height above the placement spot to block id ({@link #SHOOTER} for the head). */
    private final Map<Integer, String> structure;
    private final Material shooterMaterial;
    private final String shooterTexture;
    private final String shooterOwner;

    private final double range;
    private final long cooldown;
    private final TargetPriority priority;

    private final HitType hitType;
    private final double splashRadius;
    private final EffectType effectType;
    private final boolean pulse;
    private final long pulseRate;
    private final long pulseTotal;
    private final double amount;

    private final boolean slow;
    private final double slowPercent;
    private final long slowDuration;

    private final boolean buff;
    private final String buffType;
    private final String buffModifier;
    private final double buffPercent;

    private final String upgradeTo;
    private final int upgradeCost;

    private TowerType(String id, ConfigurationSection s) {
        this.id = id;
        this.name = s.getString("name", id);
        this.description = Collections.unmodifiableList(new ArrayList<>(s.getStringList("description")));
        Material iconMaterial = Material.matchMaterial(s.getString("icon", "STONE"));
        this.icon = iconMaterial == null || !iconMaterial.isItem() ? Material.STONE : iconMaterial;
        this.cost = Math.max(0, s.getInt("cost", 100));
        this.buyable = s.getBoolean("buyable", true);

        Map<Integer, String> blocks = new TreeMap<>();
        ConfigurationSection structureSection = s.getConfigurationSection("structure");
        if (structureSection != null) {
            for (String key : structureSection.getKeys(false)) {
                try {
                    int height = Integer.parseInt(key.trim());
                    String block = structureSection.getString(key, "").trim().toUpperCase(Locale.ROOT);
                    if (height >= 0 && height < 32 && !block.isEmpty()) {
                        blocks.put(height, block);
                    }
                } catch (NumberFormatException ignored) {
                    // Only numeric heights are blocks.
                }
            }
        }
        if (blocks.isEmpty()) {
            blocks.put(0, SHOOTER);
        }
        this.structure = Collections.unmodifiableMap(blocks);
        Material head = Material.matchMaterial(s.getString("shooter.material", "PLAYER_HEAD"));
        this.shooterMaterial = head == null || !head.isBlock() ? Material.PLAYER_HEAD : head;
        this.shooterTexture = s.getString("shooter.texture", "");
        this.shooterOwner = s.getString("shooter.owner", "");

        this.range = Math.max(1D, s.getDouble("targeting.range", 8D));
        this.cooldown = Math.max(50L, s.getLong("targeting.cooldown", 1000L));
        this.priority = TargetPriority.parse(s.getString("targeting.priority"));

        this.hitType = HitType.parse(s.getString("damage.hit-type"));
        this.splashRadius = Math.max(0.5, s.getDouble("damage.splash-radius", 2.5));
        this.effectType = EffectType.parse(s.getString("damage.effect-type"));
        this.pulse = s.getBoolean("damage.pulse.enabled", false);
        this.pulseRate = Math.max(50L, s.getLong("damage.pulse.timing.rate", 1000L));
        this.pulseTotal = Math.max(this.pulseRate, s.getLong("damage.pulse.timing.total", 3000L));
        this.amount = Math.max(0D, s.getDouble("damage.amount", 10D));

        this.slow = s.getBoolean("damage.slow.enabled", false);
        this.slowPercent = Math.max(0D, Math.min(0.95, s.getDouble("damage.slow.percent", 0.5)));
        this.slowDuration = Math.max(50L, s.getLong("damage.slow.duration", 2000L));

        this.buff = s.getBoolean("damage.buff.enabled", false);
        this.buffType = s.getString("damage.buff.type", "ANY");
        this.buffModifier = s.getString("damage.buff.modifier", "ANY");
        this.buffPercent = Math.max(0D, s.getDouble("damage.buff.percent", 1D));

        String upgrade = s.getString("upgrade.to", "");
        this.upgradeTo = upgrade == null ? "" : upgrade.trim().toLowerCase(Locale.ROOT);
        this.upgradeCost = Math.max(0, s.getInt("upgrade.cost", 0));
    }

    /** The tower in {@code root}'s {@code tower} section, or null when there is none. */
    public static TowerType read(String id, ConfigurationSection root) {
        ConfigurationSection section = root.getConfigurationSection("tower");
        return section == null ? null : new TowerType(id, section);
    }

    /** The structure's height in blocks. */
    public int height() {
        int top = 0;
        for (int key : structure.keySet()) {
            top = Math.max(top, key);
        }
        return top + 1;
    }

    /** The height of the shooting head: the {@link #SHOOTER} entry, else the top block. */
    public int shooterHeight() {
        for (Map.Entry<Integer, String> entry : structure.entrySet()) {
            if (SHOOTER.equals(entry.getValue())) {
                return entry.getKey();
            }
        }
        return height() - 1;
    }

    public boolean hasUpgrade() {
        return !upgradeTo.isEmpty();
    }

    /** Whether this tower may shoot {@code enemy} at all. */
    public boolean canHit(EnemyType enemy) {
        return effectType.matches(enemy);
    }

    /**
     * The damage of one hit (or one pulse) on {@code enemy}: {@code amount}, times the buff's
     * {@code percent} when the buff is on and the enemy matches both its {@code type} and its
     * {@code modifier}. {@code ANY} (or blank) matches every enemy.
     */
    public double damageAgainst(EnemyType enemy) {
        if (!buff) {
            return amount;
        }
        boolean typeMatches = any(buffType) || buffType.equalsIgnoreCase(enemy.getType());
        boolean modifierMatches = any(buffModifier) || enemy.hasModifier(buffModifier);
        return typeMatches && modifierMatches ? amount * buffPercent : amount;
    }

    private static boolean any(String value) {
        return value == null || value.isBlank() || "ANY".equalsIgnoreCase(value.trim());
    }

    /** Damage per second against an unbuffed enemy, for menus. */
    public double dps() {
        double perShot = pulse ? amount * Math.max(1L, pulseTotal / pulseRate) : amount;
        return perShot * 1000D / cooldown;
    }
}
