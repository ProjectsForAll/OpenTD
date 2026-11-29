package gg.drak.opentd.arena;

import com.destroystokyo.paper.profile.ProfileProperty;
import gg.drak.opentd.OpenTD;
import gg.drak.opentd.config.Messages;
import gg.drak.opentd.edit.EditService;
import gg.drak.opentd.enemy.EnemyType;
import gg.drak.opentd.enemy.Wave;
import gg.drak.opentd.enemy.WaveSet;
import gg.drak.opentd.map.MapPath;
import gg.drak.opentd.map.Offset;
import gg.drak.opentd.map.TDMap;
import gg.drak.opentd.tower.HitType;
import gg.drak.opentd.tower.TowerType;
import gg.drak.opentd.util.Cuboid;
import gg.drak.opentd.util.Tasks;
import gg.drak.opentd.util.Text;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Guardian;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Games: pasting a map into an arena instance, sending waves along its paths, towers shooting,
 * money and lives, and ending the game. Everything runs on one main-thread tick.
 *
 * <p>Players are stashed in full when they join, play in adventure mode with the game's hotbar
 * ({@link ArenaItems}) and see the map's own time of day. A game with no players left ends at
 * once; one that is won or lost sends its players back after {@code games.end-delay-seconds}.
 */
public final class ArenaService {
    /**
     * A skull item model fills the lower half of its block space, so an item display draws it
     * a quarter block below its own position. Lifting the model by that much inside the
     * display's transformation puts the head's centre on the entity, which is the point the
     * entity's yaw and pitch turn it around.
     */
    private static final Vector3f HEAD_LIFT = new Vector3f(0F, 0.25F, 0F);
    /** Ticks a head takes to swing to a new target. */
    private static final int HEAD_TURN_TICKS = 2;
    /** The guardian's eye sits this far above its feet, so its beam starts at the head's centre. */
    private static final double GUARDIAN_EYE = 0.425;

    private final OpenTD plugin;
    private final Map<UUID, ArenaInstance> byPlayer = new ConcurrentHashMap<>();
    private final List<ArenaInstance> games = new ArrayList<>();
    private MyScheduledTask ticker;

    public ArenaService(OpenTD plugin) {
        this.plugin = plugin;
    }

    private Messages messages() {
        return plugin.getMessages();
    }

    public void start() {
        Tasks.cancel(ticker);
        ticker = Tasks.timer(this::tick, 1L, 1L);
    }

    // ---- lookup -------------------------------------------------------------------------

    public ArenaInstance gameOf(Player player) {
        return player == null ? null : byPlayer.get(player.getUniqueId());
    }

    public boolean isPlaying(Player player) {
        return gameOf(player) != null;
    }

    public Collection<ArenaInstance> all() {
        return games;
    }

    /** Whether {@code entity} is an enemy of any game. */
    public static boolean isEnemy(Entity entity) {
        return entity.getPersistentDataContainer().has(OpenTD.ENEMY_KEY, PersistentDataType.BYTE);
    }

    /** Whether {@code entity} is a pad, hitbox or beam of any game. */
    public static boolean isGamePart(Entity entity) {
        return entity.getPersistentDataContainer().has(OpenTD.PART_KEY, PersistentDataType.BYTE);
    }

    // ---- starting and joining -----------------------------------------------------------

    /** Starts a new normal game of {@code map} with {@code player} in it. */
    public void play(Player player, TDMap map) {
        play(player, map, GameType.NORMAL, List.of());
    }

    /**
     * Starts a new game of {@code map} of the given {@code type} with {@code player} and
     * {@code party} in it. Party members who are playing or editing stay where they are; the rest
     * must fit the map's player limit.
     */
    public void play(Player player, TDMap map, GameType type, List<Player> party) {
        if (busy(player)) {
            messages().send(player, "general.busy");
            return;
        }
        List<Player> coming = new ArrayList<>();
        for (Player member : party) {
            if (member.isOnline() && !member.equals(player)) {
                if (busy(member)) {
                    messages().send(player, "party.member-busy", "player", member.getName());
                } else {
                    coming.add(member);
                }
            }
        }
        if (1 + coming.size() > map.getMaxPlayers()) {
            messages().send(player, "party.too-big", "map", Text.raw(map.getName()), "max", map.getMaxPlayers(),
                    "size", 1 + coming.size());
            return;
        }
        if (!map.isPlayable()) {
            messages().send(player, "map.unavailable", "map", map.getId());
            return;
        }
        WaveSet waves = plugin.getWaves().get(map.getWaveSet());
        if (waves == null || waves.getWaves().isEmpty()) {
            messages().send(player, "map.no-waves", "map", map.getId(), "waves", map.getWaveSet());
            return;
        }
        if (plugin.getSchematics() == null) {
            messages().send(player, "general.worldedit-missing");
            return;
        }
        if (!plugin.getTdWorld().isLoaded()) {
            messages().send(player, "general.world-missing");
            return;
        }
        if (!plugin.hasRoomForInstance()) {
            messages().send(player, "map.no-room");
            return;
        }
        TDMap snapshot = map.snapshot();
        World world = plugin.getTdWorld().world();
        int sizeX = snapshot.getSizeX();
        int sizeZ = snapshot.getSizeZ();
        int gap = plugin.getMainConfig().slotGap();
        int startX = plugin.getTdWorld().allocate(sizeX + gap);
        int originY = EditService.clampY(world, plugin.getMainConfig().pasteY(), snapshot.getSizeY());
        Cuboid area = new Cuboid(world.getName(), startX, world.getMinHeight(), 0,
                startX + sizeX - 1, world.getMaxHeight() - 1, sizeZ - 1);
        Cuboid footprint = new Cuboid(world.getName(), startX, originY, 0,
                startX + sizeX - 1, world.getMaxHeight() - 1, sizeZ - 1);
        ArenaInstance game = new ArenaInstance(world, startX, sizeX + gap, area, footprint, startX, originY, 0, snapshot, type, waves);
        List<Player> everyone = new ArrayList<>();
        everyone.add(player);
        everyone.addAll(coming);
        for (Player member : everyone) {
            game.getPlayers().add(member.getUniqueId());
            byPlayer.put(member.getUniqueId(), game);
            messages().send(member, "game.loading", "map", Text.raw(snapshot.getName()), "type", type.id());
        }
        games.add(game);
        plugin.getSchematics().paste(snapshot.mapFile(), world, startX, originY, 0, true)
                .whenComplete((size, error) -> Tasks.sync(() -> loaded(game, error)));
    }

    private void loaded(ArenaInstance game, Throwable error) {
        if (!games.contains(game)) {
            return;
        }
        if (error != null) {
            plugin.logSevere("Could not paste map " + game.getMap().getId() + " for a game", error);
            for (UUID uuid : new ArrayList<>(game.getPlayers())) {
                byPlayer.remove(uuid);
                messages().send(Bukkit.getPlayer(uuid), "game.load-failed", "map", game.getMap().getId());
            }
            game.getPlayers().clear();
            dispose(game);
            return;
        }
        spawnPads(game);
        game.setState(ArenaInstance.State.BUILDING);
        for (UUID uuid : new ArrayList<>(game.getPlayers())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                game.getPlayers().remove(uuid);
                byPlayer.remove(uuid);
            } else {
                admit(player, game);
            }
        }
        if (game.getPlayers().isEmpty()) {
            dispose(game);
        }
    }

    /** Puts {@code player} into the game of {@code host}. */
    public void join(Player player, Player host) {
        ArenaInstance game = gameOf(host);
        if (game == null || game.getState() == ArenaInstance.State.ENDING) {
            messages().send(player, "game.host-not-playing", "player", host.getName());
            return;
        }
        if (busy(player)) {
            messages().send(player, "general.busy");
            return;
        }
        if (game.getPlayers().size() >= game.getMap().getMaxPlayers()) {
            messages().send(player, "game.full", "max", game.getMap().getMaxPlayers());
            return;
        }
        game.getPlayers().add(player.getUniqueId());
        byPlayer.put(player.getUniqueId(), game);
        broadcast(game, "game.joined", "player", player.getName());
        if (game.getState() != ArenaInstance.State.LOADING) {
            admit(player, game);
        }
    }

    private boolean busy(Player player) {
        return isPlaying(player) || plugin.getEditor().isEditing(player);
    }

    private void admit(Player player, ArenaInstance game) {
        if (!plugin.getStashes().stashFull(player)) {
            messages().send(player, "general.error");
            game.getPlayers().remove(player.getUniqueId());
            byPlayer.remove(player.getUniqueId());
            return;
        }
        player.closeInventory();
        player.setItemOnCursor(null);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.setGameMode(GameMode.ADVENTURE);
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(maxHealth == null ? 20D : maxHealth.getValue());
        player.setFoodLevel(20);
        player.setSaturation(5F);
        player.setFireTicks(0);
        ArenaItems.give(player, game.isAutoStart());
        plugin.getPassage().allow(player);
        try {
            player.teleport(game.spawnLocation());
        } finally {
            plugin.getPassage().done(player);
        }
        boolean fly = plugin.getMainConfig().allowFlight();
        player.setAllowFlight(fly);
        player.setFlying(false);
        player.setPlayerTime(game.getMap().getVisibleTime(), false);
        messages().title(player, "game.title", "game.subtitle",
                Title.Times.times(java.time.Duration.ofMillis(250), java.time.Duration.ofSeconds(2), java.time.Duration.ofMillis(500)),
                "map", Text.raw(game.getMap().getName()), "description", Text.raw(game.getMap().getDescription()));
        messages().send(player, "game.entered", "map", Text.raw(game.getMap().getName()), "money", game.getMoney(),
                "lives", game.getLives());
        if (game.getType() == GameType.INFINITE) {
            messages().send(player, "game.infinite", "waves", game.getWaves().getWaves().size(),
                    "step", Math.round(game.getWaves().getEndlessHealthStep() * 100D));
        }
    }

    // ---- leaving ------------------------------------------------------------------------

    /** Takes {@code player} out of their game, giving them their own state back. */
    public void leave(Player player, boolean tell) {
        ArenaInstance game = byPlayer.remove(player.getUniqueId());
        if (game == null) {
            if (tell) {
                messages().send(player, "game.not-playing");
            }
            return;
        }
        game.getPlayers().remove(player.getUniqueId());
        if (game.getState() != ArenaInstance.State.LOADING) {
            restore(player);
        }
        if (tell) {
            messages().send(player, "game.left", "map", Text.raw(game.getMap().getName()));
        }
        if (game.getPlayers().isEmpty()) {
            dispose(game);
        } else {
            broadcast(game, "game.player-left", "player", player.getName());
        }
    }

    private void restore(Player player) {
        plugin.getPassage().allow(player);
        try {
            player.getInventory().clear();
            player.setItemOnCursor(null);
            player.resetPlayerTime();
            if (!plugin.getStashes().restore(player)) {
                player.setGameMode(GameMode.SURVIVAL);
                player.teleport(plugin.getMainSpawn().location());
            }
        } finally {
            plugin.getPassage().done(player);
        }
    }

    /** Ends {@code game} at once, sending everyone back. For admins. */
    public void stop(ArenaInstance game) {
        for (UUID uuid : new ArrayList<>(game.getPlayers())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                messages().send(player, "game.stopped");
                leave(player, false);
            }
        }
        game.getPlayers().clear();
        dispose(game);
    }

    /** Removes every entity, clears the pasted footprint off the main thread, then frees the stretch. */
    private void dispose(ArenaInstance game) {
        if (!games.remove(game)) {
            return;
        }
        game.setState(ArenaInstance.State.ENDING);
        for (UUID uuid : game.getPlayers()) {
            byPlayer.remove(uuid);
        }
        World world = game.getWorld();
        removeEntities(game);
        plugin.clearEntities(world, game.getArea());
        if (!plugin.getTdWorld().contains(world)) {
            return;
        }
        plugin.getSchematics().clear(world, game.getFootprint()).whenComplete((ignored, error) -> Tasks.sync(() -> {
            if (error != null) {
                plugin.logSevere("Could not clear " + game.label() + "; its space stays reserved until restart.", error);
                return;
            }
            plugin.clearEntities(world, game.getArea());
            plugin.getTdWorld().release(game.getStartX(), game.getWidth());
        }));
    }

    private static void removeEnemies(ArenaInstance game) {
        game.getEnemies().addAll(game.getIncoming());
        game.getIncoming().clear();
        for (Enemy enemy : game.getEnemies()) {
            enemy.getEntity().remove();
        }
        game.getEnemies().clear();
    }

    private void removeEntities(ArenaInstance game) {
        removeEnemies(game);
        for (UUID uuid : game.getSpotOf().keySet()) {
            remove(uuid);
        }
        for (ArenaInstance.Pad pad : game.getPads().values()) {
            remove(pad.getDisplay());
            remove(pad.getHitbox());
        }
        for (PlacedTower tower : game.getTowers().values()) {
            remove(tower.getBeamer());
            remove(tower.getHead());
        }
    }

    private static void remove(UUID uuid) {
        if (uuid == null) {
            return;
        }
        Entity entity = Bukkit.getEntity(uuid);
        if (entity != null) {
            entity.remove();
        }
    }

    /** Ends every game and gives every player their state back. For plugin shutdown. */
    public void shutdown() {
        Tasks.cancel(ticker);
        for (ArenaInstance game : new ArrayList<>(games)) {
            removeEntities(game);
            for (UUID uuid : new ArrayList<>(game.getPlayers())) {
                Player player = Bukkit.getPlayer(uuid);
                byPlayer.remove(uuid);
                if (player == null || game.getState() == ArenaInstance.State.LOADING) {
                    continue;
                }
                try {
                    restore(player);
                } catch (Throwable throwable) {
                    plugin.logSevere("Could not restore player " + player.getName() + " on shutdown", throwable);
                }
            }
        }
        games.clear();
    }

    // ---- waves --------------------------------------------------------------------------

    /** Sends the next wave, if the game is between waves. */
    public void startWave(Player player) {
        ArenaInstance game = gameOf(player);
        if (game == null) {
            messages().send(player, "game.not-playing");
            return;
        }
        if (game.getState() == ArenaInstance.State.WAVE) {
            messages().actionBar(player, "game.wave-running");
            return;
        }
        if (game.getState() != ArenaInstance.State.BUILDING) {
            return;
        }
        sendWave(game);
    }

    private void sendWave(ArenaInstance game) {
        int number = game.getWave() + 1;
        Wave wave = game.getWaves().wave(number);
        if (wave == null) {
            return;
        }
        long now = System.currentTimeMillis();
        double health = game.getWaves().healthMultiplier(number);
        game.getPending().clear();
        for (Wave.Group group : wave.getGroups()) {
            for (int i = 0; i < group.count(); i++) {
                game.getPending().add(new ArenaInstance.Spawn(now + group.after() + group.every() * i,
                        group.enemy(), group.path(), health));
            }
        }
        game.getPending().sort(Comparator.comparingLong(ArenaInstance.Spawn::at));
        game.setWave(number);
        game.setAutoStartAt(0L);
        game.setState(ArenaInstance.State.WAVE);
        String total = game.winningWave() > 0 ? String.valueOf(game.winningWave()) : "∞";
        for (Player player : players(game)) {
            messages().title(player, "game.wave-title", "game.wave-subtitle",
                    Title.Times.times(java.time.Duration.ofMillis(150), java.time.Duration.ofMillis(1200), java.time.Duration.ofMillis(300)),
                    "wave", number, "waves", total, "enemies", game.getPending().size());
            player.playSound(player.getLocation(), Sound.EVENT_RAID_HORN, 0.6F, 1.2F);
        }
    }

    public void toggleAutoStart(Player player) {
        ArenaInstance game = gameOf(player);
        if (game == null) {
            return;
        }
        game.setAutoStart(!game.isAutoStart());
        if (game.isAutoStart() && game.getState() == ArenaInstance.State.BUILDING && game.getWave() > 0) {
            game.setAutoStartAt(System.currentTimeMillis() + plugin.getMainConfig().waveDelaySeconds() * 1000L);
        } else if (!game.isAutoStart()) {
            game.setAutoStartAt(0L);
        }
        for (Player member : players(game)) {
            member.getInventory().setItem(6, ArenaItems.auto(game.isAutoStart()));
        }
        broadcast(game, game.isAutoStart() ? "game.auto-on" : "game.auto-off", "player", player.getName());
    }

    private void waveCleared(ArenaInstance game) {
        Wave wave = game.getWaves().wave(game.getWave());
        int bonus = wave == null ? 0 : wave.getBonus();
        game.setMoney(game.getMoney() + bonus);
        game.setState(ArenaInstance.State.BUILDING);
        if (game.winningWave() > 0 && game.getWave() >= game.winningWave()) {
            finish(game, true);
            return;
        }
        broadcast(game, "game.wave-cleared", "wave", game.getWave(), "bonus", bonus, "money", game.getMoney());
        if (game.isAutoStart()) {
            game.setAutoStartAt(System.currentTimeMillis() + plugin.getMainConfig().waveDelaySeconds() * 1000L);
        }
    }

    private void finish(ArenaInstance game, boolean won) {
        if (game.getState() == ArenaInstance.State.ENDING) {
            return;
        }
        game.setState(ArenaInstance.State.ENDING);
        game.setWon(won);
        game.getPending().clear();
        removeEnemies(game);
        for (Player player : players(game)) {
            messages().title(player, won ? "game.won-title" : "game.lost-title", won ? "game.won-subtitle" : "game.lost-subtitle",
                    Title.Times.times(java.time.Duration.ofMillis(250), java.time.Duration.ofSeconds(3), java.time.Duration.ofMillis(750)),
                    "wave", game.getWave(), "lives", game.getLives());
            player.playSound(player.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_WITHER_DEATH, 0.7F, 1F);
        }
        broadcast(game, won ? "game.won" : "game.lost", "map", Text.raw(game.getMap().getName()), "wave", game.getWave());
        Tasks.later(() -> {
            for (UUID uuid : new ArrayList<>(game.getPlayers())) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null) {
                    leave(player, false);
                }
            }
            dispose(game);
        }, plugin.getMainConfig().endDelaySeconds() * 20L);
    }

    // ---- the tick -----------------------------------------------------------------------

    private void tick() {
        long now = System.currentTimeMillis();
        for (ArenaInstance game : new ArrayList<>(games)) {
            if (game.getState() == ArenaInstance.State.LOADING || game.getState() == ArenaInstance.State.ENDING) {
                continue;
            }
            try {
                tick(game, now);
            } catch (Throwable throwable) {
                plugin.logSevere("The tick of " + game.label() + " failed; stopping it.", throwable);
                stop(game);
            }
        }
    }

    private void tick(ArenaInstance game, long now) {
        game.setTicks(game.getTicks() + 1);
        if (game.getState() == ArenaInstance.State.WAVE) {
            Iterator<ArenaInstance.Spawn> pending = game.getPending().iterator();
            while (pending.hasNext()) {
                ArenaInstance.Spawn spawn = pending.next();
                if (spawn.at() > now) {
                    break;
                }
                pending.remove();
                EnemyType type = plugin.getEnemies().get(spawn.enemy());
                if (type != null) {
                    spawnNew(game, type, spawn.path(), spawn.healthMultiplier());
                }
            }
        }
        game.getEnemies().addAll(game.getIncoming());
        game.getIncoming().clear();
        moveEnemies(game, now);
        if (game.getState() == ArenaInstance.State.ENDING) {
            return;
        }
        fireTowers(game, now);
        game.getEnemies().addAll(game.getIncoming());
        game.getIncoming().clear();
        if (game.getState() == ArenaInstance.State.WAVE && game.getPending().isEmpty() && game.getEnemies().isEmpty()) {
            waveCleared(game);
        } else if (game.getState() == ArenaInstance.State.BUILDING && game.getAutoStartAt() > 0 && now >= game.getAutoStartAt()) {
            sendWave(game);
        }
        if (game.getTicks() % 10 == 0 && game.getState() != ArenaInstance.State.ENDING) {
            String total = game.winningWave() > 0 ? String.valueOf(game.winningWave()) : "∞";
            for (Player player : players(game)) {
                messages().actionBar(player, game.getState() == ArenaInstance.State.WAVE ? "game.status-wave" : "game.status",
                        "wave", game.getWave(), "waves", total, "lives", game.getLives(), "money", game.getMoney(),
                        "enemies", game.getEnemies().size() + game.getPending().size());
            }
        }
    }

    private void moveEnemies(ArenaInstance game, long now) {
        for (Iterator<Enemy> it = game.getEnemies().iterator(); it.hasNext(); ) {
            Enemy enemy = it.next();
            LivingEntity entity = enemy.getEntity();
            if (enemy.isGone() || !entity.isValid()) {
                it.remove();
                continue;
            }
            double pulse = enemy.pulses(now);
            if (pulse > 0 && damage(game, enemy, pulse)) {
                it.remove();
                continue;
            }
            enemy.setTravelled(enemy.getTravelled() + enemy.speed(now) / 20D);
            if (enemy.reachedExit()) {
                it.remove();
                enemy.setGone(true);
                entity.remove();
                leak(game, enemy);
                if (game.getState() == ArenaInstance.State.ENDING) {
                    return;
                }
                continue;
            }
            Location to = enemy.position();
            entity.teleport(to);
        }
    }

    private void leak(ArenaInstance game, Enemy enemy) {
        int lost = enemy.getType().getDamage();
        game.setLives(Math.max(0, game.getLives() - lost));
        for (Player player : players(game)) {
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.6F, 0.8F);
        }
        if (game.getLives() <= 0) {
            finish(game, false);
        } else if (lost > 0) {
            broadcastBar(game, "game.leaked", "enemy", Text.raw(enemy.getType().getName()), "lost", lost, "lives", game.getLives());
        }
    }

    // ---- enemies ------------------------------------------------------------------------

    private void spawnNew(ArenaInstance game, EnemyType type, String pathId, double healthMultiplier) {
        List<MapPath> paths = game.getMap().completePaths();
        if (paths.isEmpty()) {
            return;
        }
        MapPath path = null;
        if (pathId != null && !pathId.isEmpty()) {
            MapPath named = game.getMap().getPaths().get(pathId);
            if (named != null && named.isComplete()) {
                path = named;
            }
        }
        if (path == null) {
            path = paths.get(Math.floorMod(game.getPathCursor(), paths.size()));
            game.setPathCursor(game.getPathCursor() + 1);
        }
        List<Offset> entrances = path.getEntrances();
        Offset entrance = entrances.get(ThreadLocalRandom.current().nextInt(entrances.size()));
        List<Location> route = new ArrayList<>();
        double lift = type.isAir() ? type.getFlyHeight() : 0D;
        for (Offset at : path.route(entrance)) {
            route.add(at.at(game.getWorld(), game.getOriginX(), game.getOriginY(), game.getOriginZ()).add(0, lift, 0));
        }
        spawn(game, type, route, path.getId(), 0D, type.getHealth() * healthMultiplier);
    }

    private Enemy spawn(ArenaInstance game, EnemyType type, List<Location> route, String pathId, double travelled, double health) {
        Location at = route.get(0).clone();
        Class<? extends Entity> entityClass = type.getEntity().getEntityClass();
        if (entityClass == null) {
            return null;
        }
        Entity spawned = spawnOf(game.getWorld(), at, entityClass, entity -> {
            entity.setPersistent(false);
            entity.setSilent(true);
            entity.setGravity(false);
            entity.getPersistentDataContainer().set(OpenTD.ENEMY_KEY, PersistentDataType.BYTE, (byte) 1);
            entity.setCustomNameVisible(true);
            if (entity instanceof LivingEntity) {
                LivingEntity living = (LivingEntity) entity;
                living.setAI(false);
                living.setCollidable(false);
                living.setRemoveWhenFarAway(false);
                living.setCanPickupItems(false);
                AttributeInstance scale = living.getAttribute(Attribute.SCALE);
                if (scale != null && type.getScale() != 1D) {
                    scale.setBaseValue(type.getScale());
                }
                if (living.getEquipment() != null) {
                    living.getEquipment().clear();
                }
            }
            if (entity instanceof Ageable) {
                ((Ageable) entity).setAdult();
            }
        });
        if (!(spawned instanceof LivingEntity)) {
            spawned.remove();
            return null;
        }
        Enemy enemy = new Enemy(type, (LivingEntity) spawned, route, health, pathId, travelled);
        name(enemy);
        spawned.teleport(enemy.position());
        // Joins the walking enemies at the end of the tick: this can run while they are iterated.
        game.getIncoming().add(enemy);
        return enemy;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Entity> T spawnOf(World world, Location at, Class<T> type, Consumer<Entity> setup) {
        // No vanilla spawn randomising: it would add jockey riders and gear, and a mob carrying a
        // passenger cannot be teleported along its path.
        return world.spawn(at, type, false, setup::accept);
    }

    private void name(Enemy enemy) {
        enemy.getEntity().customName(Text.mm(Text.apply("{name} <red>❤ <white>{health}",
                "name", Text.raw(enemy.getType().getName()), "health", (int) Math.ceil(enemy.getHealth()))));
    }

    /** Deals {@code amount} to {@code enemy}; true when it died of it (and is already gone). */
    private boolean damage(ArenaInstance game, Enemy enemy, double amount) {
        if (enemy.isGone()) {
            return true;
        }
        enemy.setHealth(enemy.getHealth() - amount);
        LivingEntity entity = enemy.getEntity();
        if (enemy.getHealth() > 0) {
            entity.playHurtAnimation(0F);
            name(enemy);
            return false;
        }
        enemy.setGone(true);
        Location at = entity.getLocation();
        game.getWorld().spawnParticle(Particle.POOF, at.clone().add(0, entity.getHeight() / 2, 0), 8, 0.2, 0.2, 0.2, 0.02);
        entity.remove();
        game.setMoney(game.getMoney() + enemy.getType().getReward());
        int offset = 0;
        for (Map.Entry<String, Integer> child : enemy.getType().getChildren().entrySet()) {
            EnemyType childType = plugin.getEnemies().get(child.getKey());
            if (childType == null) {
                continue;
            }
            double multiplier = enemy.getMaxHealth() / enemy.getType().getHealth();
            for (int i = 0; i < child.getValue(); i++) {
                double back = Math.max(0D, enemy.getTravelled() - 0.6 * offset++);
                spawn(game, childType, enemy.getRoute(), enemy.getPathId(), back, childType.getHealth() * multiplier);
            }
        }
        return true;
    }

    // ---- towers -------------------------------------------------------------------------

    private void fireTowers(ArenaInstance game, long now) {
        int beamTicks = plugin.getMainConfig().beamTicks();
        for (PlacedTower tower : game.getTowers().values()) {
            if (tower.getBeamer() != null && tower.getBeamOffTick() > 0 && game.getTicks() >= tower.getBeamOffTick()) {
                Entity beamer = Bukkit.getEntity(tower.getBeamer());
                if (beamer instanceof Guardian) {
                    // The laser is its own synced state; clearing the target alone leaves it drawn.
                    ((Guardian) beamer).setLaser(false);
                    ((Guardian) beamer).setTarget(null);
                }
                tower.setBeamOffTick(0L);
            }
            if (now < tower.getNextShot() || game.getEnemies().isEmpty()) {
                continue;
            }
            Enemy target = target(game, tower);
            if (target == null) {
                continue;
            }
            tower.setNextShot(now + tower.getType().getCooldown());
            shoot(game, tower, target, now, beamTicks);
        }
        game.getEnemies().removeIf(Enemy::isGone);
    }

    private static Location centre(Enemy enemy) {
        return enemy.getEntity().getLocation().add(0, enemy.getEntity().getHeight() / 2, 0);
    }

    private Enemy target(ArenaInstance game, PlacedTower tower) {
        TowerType type = tower.getType();
        Location from = tower.shooter();
        double range = type.getRange() * type.getRange();
        Enemy best = null;
        double bestScore = 0;
        for (Enemy enemy : game.getEnemies()) {
            if (enemy.isGone() || !type.canHit(enemy.getType())) {
                continue;
            }
            double distance = centre(enemy).distanceSquared(from);
            if (distance > range) {
                continue;
            }
            double score;
            switch (tower.getPriority()) {
                case LAST:
                    score = enemy.remaining();
                    break;
                case STRONG:
                    score = enemy.getHealth();
                    break;
                case WEAK:
                    score = -enemy.getHealth();
                    break;
                case CLOSE:
                    score = -distance;
                    break;
                case FIRST:
                default:
                    score = -enemy.remaining();
                    break;
            }
            if (best == null || score > bestScore) {
                best = enemy;
                bestScore = score;
            }
        }
        return best;
    }

    private void shoot(ArenaInstance game, PlacedTower tower, Enemy target, long now, int beamTicks) {
        TowerType type = tower.getType();
        Location from = tower.shooter();
        Location hit = centre(target);
        face(tower, hit);
        if (tower.getBeamer() != null) {
            Entity beamer = Bukkit.getEntity(tower.getBeamer());
            if (beamer instanceof Guardian) {
                Guardian guardian = (Guardian) beamer;
                guardian.setTarget(target.getEntity());
                guardian.setLaser(true);
                tower.setBeamOffTick(game.getTicks() + beamTicks);
            }
        } else {
            beamParticles(game.getWorld(), from, hit);
        }
        game.getWorld().playSound(from, type.getHitType() == HitType.SPLASH ? Sound.ENTITY_GENERIC_EXPLODE : Sound.ENTITY_ARROW_SHOOT,
                type.getHitType() == HitType.SPLASH ? 0.25F : 0.4F, 1.4F);
        List<Enemy> hits = new ArrayList<>();
        if (type.getHitType() == HitType.SPLASH) {
            double radius = type.getSplashRadius() * type.getSplashRadius();
            for (Enemy enemy : game.getEnemies()) {
                if (!enemy.isGone() && type.canHit(enemy.getType()) && centre(enemy).distanceSquared(hit) <= radius) {
                    hits.add(enemy);
                }
            }
            game.getWorld().spawnParticle(Particle.EXPLOSION, hit, 1, 0, 0, 0, 0);
        } else {
            hits.add(target);
            game.getWorld().spawnParticle(Particle.CRIT, hit, 6, 0.15, 0.15, 0.15, 0.1);
        }
        for (Enemy enemy : hits) {
            double amount = type.damageAgainst(enemy.getType());
            if (type.isSlow()) {
                enemy.slow(type.getSlowPercent(), now + type.getSlowDuration(), now);
                game.getWorld().spawnParticle(Particle.SNOWFLAKE, centre(enemy), 4, 0.2, 0.3, 0.2, 0.01);
            }
            if (type.isPulse()) {
                enemy.addDot(amount, type.getPulseRate(), now, type.getPulseTotal());
            } else {
                damage(game, enemy, amount);
            }
        }
    }

    private static final Particle.DustOptions BEAM = new Particle.DustOptions(Color.fromRGB(0x66E0FF), 0.8F);

    private static void beamParticles(World world, Location from, Location to) {
        double length = from.distance(to);
        for (double t = 0; t <= length; t += 0.4) {
            double f = t / length;
            world.spawnParticle(Particle.DUST, from.getX() + (to.getX() - from.getX()) * f,
                    from.getY() + (to.getY() - from.getY()) * f, from.getZ() + (to.getZ() - from.getZ()) * f,
                    1, 0, 0, 0, 0, BEAM);
        }
    }

    /**
     * Points the tower's head display straight at {@code at}, yaw and pitch. A shooter that is a
     * plain block has no head display and stays as it is.
     */
    private void face(PlacedTower tower, Location at) {
        Entity head = tower.getHead() == null ? null : Bukkit.getEntity(tower.getHead());
        if (head == null) {
            return;
        }
        Vector direction = at.toVector().subtract(tower.shooter().toVector());
        if (direction.lengthSquared() < 1.0E-6) {
            return;
        }
        Location look = head.getLocation().setDirection(direction);
        head.setRotation(look.getYaw() + (float) plugin.getMainConfig().headYawOffset(), look.getPitch());
    }

    /** Whether {@code material} is a mob or player head or skull, drawn as a turning display. */
    private static boolean isHead(Material material) {
        String name = material.name();
        return !name.contains("WALL") && (name.endsWith("_HEAD") || name.endsWith("_SKULL")) && material.isItem();
    }

    /** Builds {@code type} on spot {@code spot} for {@code player}, taking its cost from the game's money. */
    public void buy(Player player, int spot, TowerType type) {
        ArenaInstance game = gameOf(player);
        if (game == null || !canBuild(game) || game.getTowers().containsKey(spot)) {
            return;
        }
        if (game.getMoney() < type.getCost()) {
            messages().send(player, "game.too-poor", "cost", type.getCost(), "money", game.getMoney());
            return;
        }
        game.setMoney(game.getMoney() - type.getCost());
        PlacedTower tower = new PlacedTower(spot, game.spot(spot), type, type.getCost());
        // In the map before it is built, so its hitbox is sized to the structure.
        game.getTowers().put(spot, tower);
        build(game, tower);
        broadcastBar(game, "game.built", "player", player.getName(), "tower", Text.raw(type.getName()), "money", game.getMoney());
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.5F, 1.4F);
    }

    public void upgrade(Player player, int spot) {
        ArenaInstance game = gameOf(player);
        PlacedTower tower = game == null ? null : game.getTowers().get(spot);
        if (tower == null || !canBuild(game) || !tower.getType().hasUpgrade()) {
            return;
        }
        TowerType next = plugin.getTowers().get(tower.getType().getUpgradeTo());
        if (next == null) {
            messages().send(player, "game.upgrade-missing", "tower", tower.getType().getUpgradeTo());
            return;
        }
        int cost = tower.getType().getUpgradeCost();
        if (game.getMoney() < cost) {
            messages().send(player, "game.too-poor", "cost", cost, "money", game.getMoney());
            return;
        }
        game.setMoney(game.getMoney() - cost);
        unbuild(game, tower);
        tower.setType(next);
        tower.setSpent(tower.getSpent() + cost);
        build(game, tower);
        broadcastBar(game, "game.upgraded", "player", player.getName(), "tower", Text.raw(next.getName()), "money", game.getMoney());
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5F, 1.6F);
    }

    public void sell(Player player, int spot) {
        ArenaInstance game = gameOf(player);
        PlacedTower tower = game == null ? null : game.getTowers().get(spot);
        if (tower == null || game.getState() == ArenaInstance.State.ENDING) {
            return;
        }
        int refund = sellPrice(tower);
        game.setMoney(game.getMoney() + refund);
        unbuild(game, tower);
        game.getTowers().remove(spot);
        showPad(game, spot, true);
        broadcastBar(game, "game.sold", "player", player.getName(), "tower", Text.raw(tower.getType().getName()),
                "refund", refund, "money", game.getMoney());
    }

    public void cyclePriority(Player player, int spot) {
        ArenaInstance game = gameOf(player);
        PlacedTower tower = game == null ? null : game.getTowers().get(spot);
        if (tower != null) {
            tower.setPriority(tower.getPriority().next());
        }
    }

    public int sellPrice(PlacedTower tower) {
        return (int) Math.floor(tower.getSpent() * plugin.getMainConfig().sellPercent());
    }

    private static boolean canBuild(ArenaInstance game) {
        return game.getState() == ArenaInstance.State.BUILDING || game.getState() == ArenaInstance.State.WAVE;
    }

    /** Places the tower's blocks, remembering what they replace, and its beam guardian. */
    private void build(ArenaInstance game, PlacedTower tower) {
        TowerType type = tower.getType();
        for (Map.Entry<Integer, String> entry : type.getStructure().entrySet()) {
            Location at = tower.getBase().clone().add(0, entry.getKey(), 0);
            if (!game.getArea().contains(at)) {
                continue;
            }
            Block block = at.getBlock();
            tower.getReplaced().putIfAbsent(block.getLocation(), block.getBlockData().clone());
            if (TowerType.SHOOTER.equals(entry.getValue())) {
                if (isHead(type.getShooterMaterial())) {
                    block.setType(Material.AIR, false);
                    spawnHead(game, tower);
                } else {
                    block.setType(type.getShooterMaterial(), false);
                }
            } else {
                Material material = Material.matchMaterial(entry.getValue());
                block.setType(material == null || !material.isBlock() ? Material.STONE : material, false);
            }
        }
        showPad(game, tower.getSpot(), false);
        if (plugin.getMainConfig().beamEnabled()) {
            Location eye = tower.shooter().subtract(0, GUARDIAN_EYE, 0);
            Guardian guardian = game.getWorld().spawn(eye, Guardian.class, entity -> {
                entity.setPersistent(false);
                entity.setAI(false);
                entity.setSilent(true);
                entity.setInvisible(true);
                entity.setInvulnerable(true);
                entity.setGravity(false);
                entity.setCollidable(false);
                entity.setRemoveWhenFarAway(false);
                entity.getPersistentDataContainer().set(OpenTD.PART_KEY, PersistentDataType.BYTE, (byte) 1);
            });
            tower.setBeamer(guardian.getUniqueId());
            game.getSpotOf().put(guardian.getUniqueId(), tower.getSpot());
        }
    }

    /** Puts back what the tower's blocks replaced and removes its guardian. */
    private void unbuild(ArenaInstance game, PlacedTower tower) {
        List<Map.Entry<Location, BlockData>> blocks = new ArrayList<>(tower.getReplaced().entrySet());
        for (int i = blocks.size() - 1; i >= 0; i--) {
            blocks.get(i).getKey().getBlock().setBlockData(blocks.get(i).getValue(), false);
        }
        tower.getReplaced().clear();
        if (tower.getHead() != null) {
            remove(tower.getHead());
            tower.setHead(null);
        }
        if (tower.getBeamer() != null) {
            game.getSpotOf().remove(tower.getBeamer());
            remove(tower.getBeamer());
            tower.setBeamer(null);
        }
    }

    /**
     * The tower's head as an item display at the shooter's centre, so it can turn freely toward
     * its target. Turns are interpolated over {@link #HEAD_TURN_TICKS}.
     */
    private void spawnHead(ArenaInstance game, PlacedTower tower) {
        TowerType type = tower.getType();
        ItemStack item = new ItemStack(type.getShooterMaterial());
        ResolvableProfile profile = profile(type);
        if (profile != null && type.getShooterMaterial() == Material.PLAYER_HEAD) {
            item.setData(DataComponentTypes.PROFILE, profile);
        }
        ItemDisplay head = game.getWorld().spawn(tower.shooter(), ItemDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setItemStack(item);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setTransformation(new Transformation(HEAD_LIFT, new AxisAngle4f(), new Vector3f(1F, 1F, 1F), new AxisAngle4f()));
            entity.setTeleportDuration(HEAD_TURN_TICKS);
            entity.setRotation((float) plugin.getMainConfig().headYawOffset(), 0F);
            entity.getPersistentDataContainer().set(OpenTD.PART_KEY, PersistentDataType.BYTE, (byte) 1);
        });
        tower.setHead(head.getUniqueId());
    }

    /**
     * A player head's skin: a base64 {@code texture}, else the skin of player {@code owner},
     * which the client looks up by name. Null when neither is set.
     */
    private static ResolvableProfile profile(TowerType type) {
        if (type.getShooterTexture() != null && !type.getShooterTexture().isBlank()) {
            String texture = type.getShooterTexture().trim();
            return ResolvableProfile.resolvableProfile()
                    .uuid(UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8)))
                    .addProperty(new ProfileProperty("textures", texture))
                    .build();
        }
        if (type.getShooterOwner() != null && !type.getShooterOwner().isBlank()) {
            return ResolvableProfile.resolvableProfile().name(type.getShooterOwner().trim()).build();
        }
        return null;
    }

    // ---- placement pads -----------------------------------------------------------------

    /** A glowing pad and a click hitbox on every placement spot. */
    private void spawnPads(ArenaInstance game) {
        for (int i = 0; i < game.getMap().getPlacements().size(); i++) {
            Location base = game.spot(i);
            if (!game.getArea().contains(base)) {
                continue;
            }
            ArenaInstance.Pad pad = new ArenaInstance.Pad();
            Interaction hitbox = game.getWorld().spawn(base.clone().add(0.5, 0, 0.5), Interaction.class, entity -> {
                entity.setPersistent(false);
                entity.setInteractionWidth(1.0F);
                entity.setInteractionHeight(1.0F);
                entity.setResponsive(true);
                entity.getPersistentDataContainer().set(OpenTD.PART_KEY, PersistentDataType.BYTE, (byte) 1);
            });
            pad.setHitbox(hitbox.getUniqueId());
            game.getSpotOf().put(hitbox.getUniqueId(), i);
            game.getPads().put(i, pad);
            showPad(game, i, true);
        }
    }

    /** Shows ({@code shown}) or hides the pad of spot {@code index}, and fits its hitbox to what stands there. */
    private void showPad(ArenaInstance game, int index, boolean shown) {
        ArenaInstance.Pad pad = game.getPads().get(index);
        if (pad == null) {
            return;
        }
        Entity hitbox = pad.getHitbox() == null ? null : Bukkit.getEntity(pad.getHitbox());
        if (hitbox instanceof Interaction) {
            PlacedTower tower = game.getTowers().get(index);
            ((Interaction) hitbox).setInteractionHeight(shown || tower == null ? 1.0F : (float) tower.getType().height());
        }
        if (!shown) {
            remove(pad.getDisplay());
            pad.setDisplay(null);
            return;
        }
        if (pad.getDisplay() != null && Bukkit.getEntity(pad.getDisplay()) != null) {
            return;
        }
        BlockDisplay display = game.getWorld().spawn(game.spot(index), BlockDisplay.class, entity -> {
            entity.setBlock(Material.LIME_STAINED_GLASS.createBlockData());
            entity.setTransformation(new Transformation(new Vector3f(0.05F, 0F, 0.05F), new AxisAngle4f(),
                    new Vector3f(0.9F, 0.12F, 0.9F), new AxisAngle4f()));
            entity.setGlowing(true);
            entity.setGlowColorOverride(Color.fromRGB(0x55FF55));
            entity.setPersistent(false);
            entity.getPersistentDataContainer().set(OpenTD.PART_KEY, PersistentDataType.BYTE, (byte) 1);
        });
        pad.setDisplay(display.getUniqueId());
    }

    /**
     * Opens the shop or tower menu for the placement spot {@code clicked} belongs to. True when
     * the entity is part of the player's game, so the click is handled.
     */
    public boolean clicked(Player player, Entity clicked) {
        ArenaInstance game = gameOf(player);
        if (game == null) {
            return false;
        }
        Integer spot = game.getSpotOf().get(clicked.getUniqueId());
        if (spot == null) {
            return false;
        }
        if (game.getState() == ArenaInstance.State.ENDING) {
            return true;
        }
        if (game.getTowers().containsKey(spot)) {
            new TowerMenu(player, spot).open();
        } else {
            new TowerShopMenu(player, spot).open();
        }
        return true;
    }

    /**
     * The placement spot of the tower in the player's game that {@code block} is part of, or
     * null. Right clicks on a tower usually land on its blocks rather than on the hitbox that
     * wraps them.
     */
    public Integer towerAt(Player player, Block block) {
        ArenaInstance game = gameOf(player);
        if (game == null || block == null || game.getState() == ArenaInstance.State.ENDING) {
            return null;
        }
        Location at = block.getLocation();
        for (PlacedTower tower : game.getTowers().values()) {
            if (tower.getReplaced().containsKey(at)) {
                return tower.getSpot();
            }
        }
        return null;
    }

    // ---- messages -----------------------------------------------------------------------

    public List<Player> players(ArenaInstance game) {
        List<Player> out = new ArrayList<>();
        for (UUID uuid : game.getPlayers()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                out.add(player);
            }
        }
        return out;
    }

    private void broadcast(ArenaInstance game, String key, Object... placeholders) {
        for (Player player : players(game)) {
            messages().send(player, key, placeholders);
        }
    }

    private void broadcastBar(ArenaInstance game, String key, Object... placeholders) {
        for (Player player : players(game)) {
            messages().actionBar(player, key, placeholders);
        }
    }

    /** The names of every game's players, for admin listings. */
    public String describe(ArenaInstance game) {
        List<String> names = new ArrayList<>();
        for (Player player : players(game)) {
            names.add(player.getName());
        }
        return game.label() + " (" + game.getType().id() + ", " + game.getState().name().toLowerCase(Locale.ROOT) + ", wave " + game.getWave()
                + ", " + String.join(", ", names) + ")";
    }
}
