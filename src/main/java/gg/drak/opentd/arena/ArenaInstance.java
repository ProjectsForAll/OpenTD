package gg.drak.opentd.arena;

import gg.drak.opentd.enemy.WaveSet;
import gg.drak.opentd.instance.Instance;
import gg.drak.opentd.map.TDMap;
import gg.drak.opentd.util.Cuboid;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * One game of a map: an arena instance pasted for it, its players, money, lives, the current
 * wave, the enemies on the paths and the towers on the placement spots.
 *
 * <p>The game keeps a {@link TDMap#snapshot() snapshot} of the map, so saving or reloading the
 * map never changes a game in progress. Money and lives are shared by every player. Its
 * {@link GameType} decides whether the wave set ends or plays forever.
 */
@Getter
public final class ArenaInstance extends Instance {
    public enum State {
        /** The map is being pasted. */
        LOADING,
        /** Between waves: towers can be bought and the next wave started. */
        BUILDING,
        /** A wave is being sent. */
        WAVE,
        /** Won or lost; players are sent back shortly. */
        ENDING
    }

    private final TDMap map;
    private final GameType type;
    /** The map's wave set, made endless for an {@link GameType#INFINITE} game. */
    private final WaveSet waves;
    /** The map's pasted footprint, from its lowest layer to the top of the world: what is cleared. */
    private final Cuboid footprint;
    private final Set<UUID> players = new LinkedHashSet<>();

    @Setter
    private State state = State.LOADING;
    @Setter
    private int money;
    @Setter
    private int lives;
    /** The wave being played or just cleared; 0 before the first. */
    @Setter
    private int wave;
    @Setter
    private boolean autoStart;
    /** When auto-start sends the next wave, in epoch ms; 0 for not scheduled. */
    @Setter
    private long autoStartAt;
    @Setter
    private boolean won;
    /** Enemies still to come this wave, in spawn order. */
    private final List<Spawn> pending = new ArrayList<>();
    private final List<Enemy> enemies = new ArrayList<>();
    /** Enemies spawned this tick, added to {@link #enemies} once nothing iterates it. */
    private final List<Enemy> incoming = new ArrayList<>();
    /** Towers by placement spot index. */
    private final Map<Integer, PlacedTower> towers = new LinkedHashMap<>();
    /** The clickable entities of each placement spot, by spot index. */
    private final Map<Integer, Pad> pads = new LinkedHashMap<>();
    /** Every clickable or beam entity of the game, to the placement spot it belongs to. */
    private final Map<UUID, Integer> spotOf = new HashMap<>();
    /** Which complete path the next enemy without one of its own walks. */
    @Setter
    private int pathCursor;
    /** Ticks this game has run, for beam timing. */
    @Setter
    private long ticks;

    ArenaInstance(World world, int startX, int width, Cuboid area, Cuboid footprint, int originX, int originY, int originZ,
                  TDMap map, GameType type, WaveSet waves) {
        super(world, startX, width, area, originX, originY, originZ);
        this.map = map;
        this.type = type;
        this.waves = type == GameType.INFINITE ? waves.asEndless() : waves;
        this.footprint = footprint;
        this.money = map.getStartingMoney();
        this.lives = map.getLives();
    }

    public Location spawnLocation() {
        return map.getSpawn().at(getWorld(), getOriginX(), getOriginY(), getOriginZ());
    }

    /** Placement spot {@code index}'s block in the world. */
    public Location spot(int index) {
        gg.drak.opentd.map.Offset at = map.getPlacements().get(index);
        return new Location(getWorld(), getOriginX() + at.blockX(), getOriginY() + at.blockY(), getOriginZ() + at.blockZ());
    }

    /** The number of waves that win, or 0 when the wave set is endless. */
    public int winningWave() {
        return waves.winningWave();
    }

    @Override
    public String label() {
        return "game#" + getNumber() + " " + map.getId();
    }

    /** An enemy still to be sent this wave. */
    @lombok.Value
    @lombok.experimental.Accessors(fluent = true)
    public static final class Spawn {
        /** Epoch ms it comes out at. */
        private final long at;
        private final String enemy;
        /** Empty for the next complete path in turn. */
        private final String path;
        private final double healthMultiplier;
    }

    /** A placement spot's entities: the pad shown while it is empty and the click hitbox. */
    @Getter
    @Setter
    public static final class Pad {
        private UUID display;
        private UUID hitbox;
    }
}
