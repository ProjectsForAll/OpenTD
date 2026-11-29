package gg.drak.tacotd;

import gg.drak.tacotd.arena.ArenaListener;
import gg.drak.tacotd.arena.ArenaService;
import gg.drak.tacotd.commands.PosCommand;
import gg.drak.tacotd.commands.TacoCommand;
import gg.drak.tacotd.config.MainConfig;
import gg.drak.tacotd.config.Messages;
import gg.drak.tacotd.edit.EditListener;
import gg.drak.tacotd.edit.EditService;
import gg.drak.tacotd.enemy.EnemyRegistry;
import gg.drak.tacotd.enemy.WaveRegistry;
import gg.drak.tacotd.instance.InstanceListener;
import gg.drak.tacotd.instance.Passage;
import gg.drak.tacotd.map.MapRegistry;
import gg.drak.tacotd.map.Schematics;
import gg.drak.tacotd.map.WorldEditBridge;
import gg.drak.tacotd.party.PartyService;
import gg.drak.tacotd.profile.MainSpawn;
import gg.drak.tacotd.profile.StashService;
import gg.drak.tacotd.tower.TowerRegistry;
import gg.drak.tacotd.util.Cuboid;
import gg.drak.tacotd.world.TDWorld;
import gg.drak.tacotd.world.VoidGenerator;
import host.plas.bou.BetterPlugin;
import lombok.Getter;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;

/**
 * TacoTD: a tower defense game. Admins build maps in edit instances (bounds, player spawn, enemy
 * paths with their entrances and exits, and tower placement blocks); players play them in arena
 * instances pasted into the TacoTD void world, building towers from {@code towers/} against
 * waves from {@code waves.yml}.
 *
 * <p>Services are created in dependency order in {@link #onBaseEnabled()}; anything that needs
 * another service reaches it through the getters here.
 */
@Getter
public final class TacoTD extends BetterPlugin {
    /** On every enemy entity of a game. */
    public static final NamespacedKey ENEMY_KEY = new NamespacedKey("tacotd", "enemy");
    /** On every pad, hitbox and beam guardian of a game. */
    public static final NamespacedKey PART_KEY = new NamespacedKey("tacotd", "game-part");

    @Getter
    private static TacoTD instance;

    private MainConfig mainConfig;
    private Messages messages;
    private EnemyRegistry enemies;
    private WaveRegistry waves;
    private TowerRegistry towers;
    private MapRegistry maps;
    private TDWorld tdWorld;
    private MainSpawn mainSpawn;
    private StashService stashes;
    private Passage passage;
    private Schematics schematics;
    private ArenaService arenas;
    private EditService editor;
    private PartyService parties;

    @Override
    public void onBaseEnabled() {
        instance = this;
        mainConfig = new MainConfig(this);
        messages = new Messages(this);

        enemies = new EnemyRegistry(this);
        enemies.load();
        waves = new WaveRegistry(this);
        waves.load();
        towers = new TowerRegistry(this);
        towers.load();
        maps = new MapRegistry(this);
        maps.load();
        tdWorld = new TDWorld(this);
        mainSpawn = new MainSpawn(this);
        stashes = new StashService(this);
        passage = new Passage();
        String worldEdit = WorldEditBridge.source();
        if (worldEdit != null) {
            schematics = new Schematics();
            logInfo("Using the WorldEdit API from " + worldEdit + ".");
        } else {
            logWarning("WorldEdit is not installed (as a plugin or a NeoForge mod): maps cannot be played or edited until it is.");
        }
        arenas = new ArenaService(this);
        editor = new EditService(this);
        parties = new PartyService(this);

        tdWorld.start();

        registerListener(new InstanceListener(this));
        registerListener(new EditListener(this));
        registerListener(new ArenaListener(this));

        new TacoCommand();
        new PosCommand("tdpos1", true);
        new PosCommand("tdpos2", false);

        arenas.start();
        editor.start();

        // Players already online (a reload) who were in an instance get their state back.
        for (Player player : getServer().getOnlinePlayers()) {
            if (stashes.has(player)) {
                stashes.restore(player);
            }
        }

        logInfo("TacoTD " + getPluginMeta().getVersion() + " enabled with " + maps.all().size() + " maps, "
                + towers.all().size() + " towers and " + enemies.all().size() + " enemies.");
    }

    @Override
    public void onBaseDisable() {
        // Players and editors get their state back before the server saves and kicks players.
        if (arenas != null) {
            arenas.shutdown();
        }
        if (editor != null) {
            editor.shutdown();
        }
        if (stashes != null) {
            stashes.restoreAll(getServer().getOnlinePlayers());
        }
        if (tdWorld != null) {
            tdWorld.shutdown();
        }
        if (schematics != null) {
            schematics.shutdown();
        }
        instance = null;
    }

    /** Re-reads the config files, enemies, waves, towers and maps. Running games keep what they started with. */
    public void reloadAll() {
        mainConfig.reloadResource(true);
        messages.reloadResource(true);
        enemies.load();
        waves.load();
        towers.load();
        maps.load();
    }

    /**
     * Whether the WorldEdit API is installed: the WorldEdit or FastAsyncWorldEdit plugin, or the
     * WorldEdit mod on a NeoForge hybrid.
     */
    public static boolean worldEditPresent() {
        return WorldEditBridge.available();
    }

    /** Whether another instance, played or edited, may be made now. */
    public boolean hasRoomForInstance() {
        return arenas.all().size() + editor.all().size() < mainConfig.maxInstances();
    }

    /** Removes every entity but players inside {@code area}: enemies, pads, markers and the rest. */
    public void clearEntities(World world, Cuboid area) {
        if (world == null) {
            return;
        }
        for (Entity entity : world.getNearbyEntities(area.box())) {
            if (!(entity instanceof Player)) {
                entity.remove();
            }
        }
    }

    /** {@code generator: TacoTD} in {@code bukkit.yml} or a world manager makes an empty world. */
    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return new VoidGenerator();
    }
}
