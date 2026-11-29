package gg.drak.opentd.world;

import gg.drak.opentd.OpenTD;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.entity.Player;

/**
 * The OpenTD world ({@code world.name}, {@code opentd_world} by default): an empty void world
 * every instance, played or edited, is pasted into.
 *
 * <p>Instances sit side by side along X at {@code z = 0}. Each holds a stretch of X as wide as
 * its map plus {@code world.slot-gap}; a stretch is only handed out again once the instance that
 * held it has been cleared, since maps are pasted without their air and would otherwise mix with
 * whatever was left there.
 *
 * <p>The world is frozen at night ({@code world.time}) so enemies never burn in daylight; each
 * player sees their map's own time instead ({@link Player#setPlayerTime}). Its blocks are wiped
 * on every start and it is never saved: every map is kept as a schematic in its own folder.
 */
public final class TDWorld {
    private static final String[] CHUNK_DATA = {"region", "entities", "poi"};

    private final OpenTD plugin;
    /** Freed stretches of X: {start, width}. */
    private final List<int[]> free = new ArrayList<>();
    private int nextX;
    private World world;

    public TDWorld(OpenTD plugin) {
        this.plugin = plugin;
    }

    // ---- lifecycle ----------------------------------------------------------------------

    /** Creates or loads the world, wiping any blocks left from an earlier run. */
    public void start() {
        String name = plugin.getMainConfig().worldName();
        try {
            world = create(name);
            File folder = world.getWorldFolder();
            if (hasChunks(folder)) {
                // Region files are held open while the world is loaded, so it is unloaded first.
                if (!Bukkit.unloadWorld(world, false)) {
                    throw new IllegalStateException("World " + name + " could not be unloaded to clear it");
                }
                wipe(folder);
                world = create(name);
            }
        } catch (RuntimeException exception) {
            plugin.logSevere("Could not create the OpenTD world " + name + "; no map can be played or edited.", exception);
            world = null;
        }
    }

    private World create(String name) {
        World created = new WorldCreator(name)
                .generator(new VoidGenerator())
                .environment(World.Environment.NORMAL)
                .type(WorldType.FLAT)
                .generateStructures(false)
                .createWorld();
        if (created == null) {
            throw new IllegalStateException("The server did not create world " + name);
        }
        created.setAutoSave(false);
        configure(created);
        return created;
    }

    /**
     * Gamerules of the OpenTD world. Each is written to {@code world.gamerules.<rule>} in
     * {@code config.yml} with the default below and read back from there, so a server can
     * change any of them. Nothing spawns, drops, burns or changes on its own: every enemy comes
     * from a wave.
     */
    private void configure(World target) {
        Map<GameRule<?>, Object> rules = new LinkedHashMap<>();
        rules.put(GameRules.ADVANCE_TIME, false);
        rules.put(GameRules.ADVANCE_WEATHER, false);
        // 0 stops fire spreading or burning out around any player: the 26.x form of doFireTick.
        rules.put(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        rules.put(GameRules.BLOCK_DROPS, false);
        rules.put(GameRules.SPAWN_MOBS, false);
        rules.put(GameRules.SPAWN_MONSTERS, false);
        rules.put(GameRules.SPAWN_PATROLS, false);
        rules.put(GameRules.SPAWN_PHANTOMS, false);
        rules.put(GameRules.SPAWN_WANDERING_TRADERS, false);
        rules.put(GameRules.SPAWN_WARDENS, false);
        rules.put(GameRules.SPAWNER_BLOCKS_WORK, false);
        rules.put(GameRules.MOB_DROPS, false);
        rules.put(GameRules.ENTITY_DROPS, false);
        rules.put(GameRules.COMMAND_BLOCK_OUTPUT, false);
        for (Map.Entry<GameRule<?>, Object> entry : rules.entrySet()) {
            try {
                apply(target, entry.getKey(), entry.getValue());
            } catch (RuntimeException exception) {
                plugin.logWarning("Could not set gamerule " + entry.getKey().getKey().getKey() + ": " + exception.getMessage());
            }
        }
        // Peaceful would remove hostile enemies the moment they spawn.
        target.setDifficulty(Difficulty.NORMAL);
        target.setTime(plugin.getMainConfig().worldTime());
        target.setStorm(false);
        target.setThundering(false);
        target.setSpawnLocation(0, plugin.getMainConfig().editHeight(), 0);
    }

    @SuppressWarnings("unchecked")
    private <T> void apply(World target, GameRule<T> rule, Object fallback) {
        Object value = plugin.getMainConfig().gameRule(rule.getKey().getKey(), fallback);
        Class<T> type = rule.getType();
        if (type == Integer.class && value instanceof Number) {
            value = ((Number) value).intValue();
        } else if (type == Boolean.class && value instanceof String) {
            value = Boolean.parseBoolean((String) value);
        } else if (type == Integer.class && value instanceof String) {
            value = Integer.parseInt(((String) value).trim());
        }
        if (!type.isInstance(value)) {
            throw new IllegalArgumentException("expected " + type.getSimpleName() + ", got " + value);
        }
        target.setGameRule(rule, (T) value);
    }

    /** Whether a world folder holds saved chunks, entities or POIs. */
    private static boolean hasChunks(File folder) {
        if (folder == null) {
            return false;
        }
        for (String part : CHUNK_DATA) {
            String[] files = new File(folder, part).list();
            if (files != null && files.length > 0) {
                return true;
            }
        }
        return false;
    }

    /** Deletes the chunk, entity and POI data of a world folder; level settings stay. */
    private void wipe(File folder) {
        for (String part : CHUNK_DATA) {
            Path dir = new File(folder, part).toPath();
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(dir)) {
                List<Path> paths = new ArrayList<>();
                walk.forEach(paths::add);
                paths.sort(Comparator.reverseOrder());
                for (Path path : paths) {
                    if (!path.equals(dir)) {
                        Files.deleteIfExists(path);
                    }
                }
            } catch (IOException exception) {
                plugin.logWarning("Could not clear " + dir + ": " + exception.getMessage());
            }
        }
    }

    /** Sends everyone out and unloads the world without saving. For plugin shutdown. */
    public void shutdown() {
        if (world == null) {
            return;
        }
        for (Player player : world.getPlayers()) {
            player.teleport(plugin.getMainSpawn().location());
        }
        if (!Bukkit.unloadWorld(world, false)) {
            plugin.logWarning("Could not unload " + world.getName() + "; it is wiped on the next start anyway.");
        }
        world = null;
    }

    public World world() {
        return world;
    }

    public boolean isLoaded() {
        return world != null;
    }

    public boolean contains(World candidate) {
        return world != null && world.equals(candidate);
    }

    // ---- slots --------------------------------------------------------------------------

    /**
     * The start of a stretch of X at least {@code width} wide, gap included: a freed one if it
     * fits, else new space past every stretch handed out so far.
     */
    public synchronized int allocate(int width) {
        for (Iterator<int[]> iterator = free.iterator(); iterator.hasNext(); ) {
            int[] range = iterator.next();
            if (range[1] >= width) {
                iterator.remove();
                if (range[1] > width) {
                    free.add(new int[]{range[0] + width, range[1] - width});
                }
                return range[0];
            }
        }
        int start = nextX;
        nextX += width;
        return start;
    }

    /** Gives a stretch back. Only call this once its blocks and entities are gone. */
    public synchronized void release(int start, int width) {
        free.add(new int[]{start, width});
    }
}
