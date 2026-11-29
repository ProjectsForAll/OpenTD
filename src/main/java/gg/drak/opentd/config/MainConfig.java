package gg.drak.opentd.config;

import gg.drak.opentd.OpenTD;
import gg.drak.thebase.storage.resources.flat.simple.SimpleConfiguration;

/**
 * {@code config.yml}. Every value is read through {@code getOrSetDefault}, so a key missing
 * from the file is written back with its default the first time it is read.
 *
 * <p>{@link #init()} runs from the superclass constructor, before this class's field
 * initializers, so the class keeps no instance fields of its own.
 */
public final class MainConfig extends SimpleConfiguration {
    public MainConfig(OpenTD plugin) {
        super("config.yml", plugin, false);
    }

    @Override
    public void init() {
        worldName();
        instanceSize();
        slotGap();
        pasteY();
        editHeight();
        maxInstances();
        worldTime();
        mainSpawnLocation();
        defaultLives();
        defaultMoney();
        defaultMaxPlayers();
        defaultWaveSet();
        defaultVisibleTime();
        sellPercent();
        waveDelaySeconds();
        endDelaySeconds();
        allowFlight();
        partyMaxSize();
        partyInviteSeconds();
        beamEnabled();
        beamTicks();
        headYawOffset();
        flyHeight();
    }

    // ---- world --------------------------------------------------------------------------

    /**
     * The void world every instance lives in. Its blocks are wiped on every start: instances
     * are pasted from the maps' saved schematics, never kept.
     */
    public String worldName() {
        return getOrSetDefault("world.name", "opentd_world");
    }

    /**
     * The build area of an edit instance, in blocks along X and Z: the most a map can span. A
     * saved map larger than this still gets room for itself plus a margin.
     */
    public int instanceSize() {
        return Math.max(64, getOrSetDefault("world.instance-size", 512));
    }

    /** Empty blocks left between two instances. */
    public int slotGap() {
        return Math.max(16, getOrSetDefault("world.slot-gap", 64));
    }

    /** The height a map's lowest layer is pasted at. */
    public int pasteY() {
        return getOrSetDefault("world.paste-y", 64);
    }

    /** Where an editor starts in an empty edit instance, as a height. */
    public int editHeight() {
        return getOrSetDefault("world.edit-height", 100);
    }

    /** The most instances (played and edited) that may exist at once. */
    public int maxInstances() {
        return Math.max(1, getOrSetDefault("world.max-instances", 32));
    }

    /**
     * The real time of day of the OpenTD world, frozen. Night by default so mobs never burn;
     * what each player sees is the map's {@code settings.time} instead.
     */
    public int worldTime() {
        return getOrSetDefault("world.time", 18000);
    }

    /**
     * A gamerule of the OpenTD world, keyed by the rule's id ({@code advance_time},
     * {@code block_drops}, ...). {@code fallback} is written to the file the first time.
     */
    public Object gameRule(String rule, Object fallback) {
        return getOrSetDefault("world.gamerules." + rule, fallback);
    }

    // ---- main spawn ---------------------------------------------------------------------

    /**
     * Where players go when they have nowhere else to return to, stored as
     * {@code world;x;y;z;yaw;pitch}. Blank means the main world's spawn.
     */
    public String mainSpawnLocation() {
        return getOrSetDefault("main-spawn.location", "");
    }

    public void setMainSpawnLocation(String value) {
        write("main-spawn.location", value);
    }

    // ---- map defaults -------------------------------------------------------------------

    /** Lives a new map starts a game with. */
    public int defaultLives() {
        return Math.max(1, getOrSetDefault("maps.defaults.lives", 100));
    }

    /** Money a new map starts a game with. */
    public int defaultMoney() {
        return Math.max(0, getOrSetDefault("maps.defaults.starting-money", 650));
    }

    public int defaultMaxPlayers() {
        return Math.max(1, getOrSetDefault("maps.defaults.max-players", 4));
    }

    /** The wave set ({@code waves.yml}) a new map plays. */
    public String defaultWaveSet() {
        return getOrSetDefault("maps.defaults.waves", "default");
    }

    /** The time of day players see on a new map. */
    public int defaultVisibleTime() {
        return getOrSetDefault("maps.defaults.time", 18000);
    }

    // ---- games --------------------------------------------------------------------------

    /** The share of what was spent on a tower given back when it is sold, 0 to 1. */
    public double sellPercent() {
        return Math.max(0D, Math.min(1D, decimal("games.sell-percent", 0.7)));
    }

    /** Seconds between one wave ending and the next starting, when auto-start is on. */
    public int waveDelaySeconds() {
        return Math.max(0, getOrSetDefault("games.auto-start-delay-seconds", 3));
    }

    /** Seconds between a game ending and its players being sent back. */
    public int endDelaySeconds() {
        return Math.max(0, getOrSetDefault("games.end-delay-seconds", 5));
    }

    /** Whether players can fly over the map while playing. */
    public boolean allowFlight() {
        return getOrSetDefault("games.allow-flight", true);
    }

    // ---- parties ------------------------------------------------------------------------

    /** The most players a party holds, its leader included. */
    public int partyMaxSize() {
        return Math.max(2, getOrSetDefault("parties.max-size", 4));
    }

    /** Seconds a party invite stays open. */
    public int partyInviteSeconds() {
        return Math.max(5, getOrSetDefault("parties.invite-seconds", 60));
    }

    // ---- effects ------------------------------------------------------------------------

    /** Whether tower shots draw a guardian beam to their target. */
    public boolean beamEnabled() {
        return getOrSetDefault("effects.guardian-beam", true);
    }

    /** How long a shot's guardian beam stays visible, in ticks. */
    public int beamTicks() {
        return Math.max(2, getOrSetDefault("effects.beam-ticks", 8));
    }

    /**
     * Degrees added to a tower head's yaw when it turns to its target. 0 points the face at the
     * target; 180 turns it around, for a head model whose face is drawn on its back.
     */
    public double headYawOffset() {
        return decimal("effects.head-yaw-offset", 0.0);
    }

    /** How far above the path AIR enemies fly when their own {@code fly-height} is unset. */
    public double flyHeight() {
        return decimal("enemies.default-fly-height", 3.0);
    }

    /** A decimal setting; a whole number written in the file reads as one too. */
    private double decimal(String key, double fallback) {
        Object value = getOrSetDefault(key, (Object) fallback);
        return value instanceof Number ? ((Number) value).doubleValue() : fallback;
    }
}
