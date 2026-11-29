package gg.drak.tacotd.edit;

import gg.drak.tacotd.TacoTD;
import gg.drak.tacotd.config.Messages;
import gg.drak.tacotd.map.MapPath;
import gg.drak.tacotd.map.Offset;
import gg.drak.tacotd.map.TDMap;
import gg.drak.tacotd.util.Cuboid;
import gg.drak.tacotd.util.Locations;
import gg.drak.tacotd.util.Tasks;
import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Edit sessions, modelled on DungeonQuest's: {@code /td admin edit <map>} makes a new edit
 * instance in the TacoTD world, pastes the map's schematic into it and puts the admin there in
 * creative with the editor's tools. Their own state is stashed first and given back when they
 * leave, quit or the server stops. A new map starts as a blank edit instance.
 *
 * <p>Saving writes the bounds' blocks to the map's {@code map.schem}, and its name, description,
 * spawn, paths and placement spots, relative to the bounds' lowest corner, to its
 * {@code config.yml}. Games already going keep what they started with.
 */
public final class EditService {
    /** Blocks of room around a pasted map in an edit instance, so the map can grow. */
    private static final int MARGIN = 32;
    private static final Pattern PATH_ID = Pattern.compile("[a-z0-9_-]{1,24}");

    private final TacoTD plugin;
    private final Map<UUID, EditInstance> sessions = new ConcurrentHashMap<>();
    private MyScheduledTask ticker;

    public EditService(TacoTD plugin) {
        this.plugin = plugin;
    }

    private Messages messages() {
        return plugin.getMessages();
    }

    public void start() {
        Tasks.cancel(ticker);
        ticker = Tasks.timer(this::tick, 10L, 10L);
    }

    public static boolean validPathId(String id) {
        return id != null && PATH_ID.matcher(id).matches();
    }

    // ---- lookup -------------------------------------------------------------------------

    public EditInstance session(Player player) {
        return player == null ? null : sessions.get(player.getUniqueId());
    }

    public boolean isEditing(Player player) {
        return session(player) != null;
    }

    public EditInstance sessionFor(TDMap map) {
        for (EditInstance session : sessions.values()) {
            if (session.getMap() == map) {
                return session;
            }
        }
        return null;
    }

    public Collection<EditInstance> all() {
        return sessions.values();
    }

    // ---- entering -----------------------------------------------------------------------

    /** Opens a new edit instance of {@code map} for {@code player}. */
    public void enter(Player player, TDMap map) {
        EditInstance own = session(player);
        if (own != null) {
            messages().send(player, "edit.already-editing", "map", own.getMap().getId());
            return;
        }
        EditInstance other = sessionFor(map);
        if (other != null) {
            Player editor = Bukkit.getPlayer(other.getEditor());
            messages().send(player, "edit.taken", "map", map.getId(), "player", editor == null ? "someone" : editor.getName());
            return;
        }
        if (plugin.getArenas().isPlaying(player)) {
            messages().send(player, "general.busy");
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
        EditInstance session = create(player, map);
        sessions.put(player.getUniqueId(), session);
        if (!map.hasMap()) {
            admit(player, session);
            messages().send(player, "edit.entered-empty");
            return;
        }
        messages().send(player, "edit.loading", "map", map.getId());
        plugin.getSchematics().paste(map.mapFile(), session.getWorld(), session.getOriginX(), session.getOriginY(),
                session.getOriginZ(), true).whenComplete((size, error) -> Tasks.sync(() -> {
            if (sessions.get(player.getUniqueId()) != session) {
                return;
            }
            if (error != null) {
                plugin.logSevere("Could not paste map " + map.getId() + " for editing", error);
                messages().send(player, "game.load-failed", "map", map.getId());
                sessions.remove(player.getUniqueId());
                dispose(session);
                return;
            }
            load(session);
            if (!player.isOnline()) {
                sessions.remove(player.getUniqueId());
                dispose(session);
                return;
            }
            admit(player, session);
        }));
    }

    /**
     * A new edit instance in a free stretch of the TacoTD world: {@code world.instance-size}
     * square at full world height, or the map plus a margin when the map is larger. The map, if
     * any, is pasted in the middle so it can grow in every direction.
     */
    private EditInstance create(Player player, TDMap map) {
        World world = plugin.getTdWorld().world();
        int gap = plugin.getMainConfig().slotGap();
        int size = plugin.getMainConfig().instanceSize();
        boolean pasted = map.hasMap();
        int mapX = pasted ? map.getSizeX() : 0;
        int mapZ = pasted ? map.getSizeZ() : 0;
        int sizeX = Math.max(size, mapX + MARGIN * 2);
        int sizeZ = Math.max(size, mapZ + MARGIN * 2);
        int startX = plugin.getTdWorld().allocate(sizeX + gap);
        // The map's lowest corner sits at z = 0 like every instance's; the area is centred on it.
        int minZ = -(sizeZ - mapZ) / 2;
        Cuboid area = new Cuboid(world.getName(), startX, world.getMinHeight(), minZ,
                startX + sizeX - 1, world.getMaxHeight() - 1, minZ + sizeZ - 1);
        int originX = startX + (sizeX - mapX) / 2;
        int originY = pasted ? clampY(world, plugin.getMainConfig().pasteY(), map.getSizeY())
                : plugin.getMainConfig().editHeight();
        EditInstance session = new EditInstance(world, startX, sizeX + gap, area, originX, originY, 0,
                player.getUniqueId(), map);
        if (pasted) {
            session.touch(new Cuboid(world.getName(), originX, originY, 0,
                    originX + mapX - 1, originY + map.getSizeY() - 1, mapZ - 1));
        }
        touchLoaded(session);
        return session;
    }

    /** Records the chunks of the session's area that are loaded right now. */
    private static void touchLoaded(EditInstance session) {
        for (Chunk chunk : session.getWorld().getLoadedChunks()) {
            session.touchChunk(chunk.getX(), chunk.getZ());
        }
    }

    /** Records a chunk of the TacoTD world being loaded, for every session whose area holds it. */
    public void chunkLoaded(Chunk chunk) {
        for (EditInstance session : sessions.values()) {
            if (session.getWorld().equals(chunk.getWorld())) {
                session.touchChunk(chunk.getX(), chunk.getZ());
            }
        }
    }

    public static int clampY(World world, int wanted, int height) {
        int top = world.getMaxHeight() - height;
        return Math.max(world.getMinHeight(), Math.min(wanted, top));
    }

    /** Turns the map's saved offsets into locations in the freshly pasted edit instance. */
    private void load(EditInstance session) {
        TDMap map = session.getMap();
        World world = session.getWorld();
        int x = session.getOriginX();
        int y = session.getOriginY();
        int z = session.getOriginZ();
        session.setBounds(new Cuboid(world.getName(), x, y, z,
                x + map.getSizeX() - 1, y + map.getSizeY() - 1, z + map.getSizeZ() - 1));
        session.setSpawn(map.getSpawn() == null ? null : map.getSpawn().at(world, x, y, z));
        session.getPaths().clear();
        for (MapPath path : map.getPaths().values()) {
            EditInstance.EditPath edited = new EditInstance.EditPath(path.getId());
            for (Offset at : path.getEntrances()) {
                edited.getEntrances().add(at.at(world, x, y, z));
            }
            for (Offset at : path.getPoints()) {
                edited.getPoints().add(at.at(world, x, y, z));
            }
            for (Offset at : path.getExits()) {
                edited.getExits().add(at.at(world, x, y, z));
            }
            session.getPaths().put(path.getId(), edited);
        }
        if (!session.getPaths().isEmpty()) {
            session.setCurrentPath(session.getPaths().keySet().iterator().next());
        }
        session.getPlacements().clear();
        for (Offset at : map.getPlacements()) {
            session.getPlacements().add(new EditInstance.Placement(
                    new Location(world, x + at.blockX(), y + at.blockY(), z + at.blockZ())));
        }
    }

    /** Stashes the editor, gives them creative and the tools, and puts them in the instance. */
    private void admit(Player player, EditInstance session) {
        if (!plugin.getStashes().stashFull(player)) {
            messages().send(player, "general.error");
            sessions.remove(player.getUniqueId());
            dispose(session);
            return;
        }
        player.closeInventory();
        player.getInventory().clear();
        player.setItemOnCursor(null);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.setGameMode(GameMode.CREATIVE);
        player.setFireTicks(0);
        player.setFoodLevel(20);
        EditTools.giveAll(player);
        plugin.getPassage().allow(player);
        try {
            player.teleport(session.viewpoint(plugin.getMainConfig().editHeight()));
        } finally {
            plugin.getPassage().done(player);
        }
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setPlayerTime(session.getMap().getVisibleTime(), false);
        for (EditInstance.Placement placement : session.getPlacements()) {
            mark(session, placement);
        }
        session.setLoading(false);
        messages().send(player, "edit.entered", "map", session.getMap().getId());
    }

    // ---- leaving ------------------------------------------------------------------------

    /** Leaves the edit session without saving; the player gets their own state back. */
    public void exit(Player player) {
        EditInstance session = session(player);
        if (session == null) {
            messages().send(player, "edit.not-editing");
            return;
        }
        boolean dirty = session.isDirty();
        end(player, session);
        messages().send(player, dirty ? "edit.discarded" : "edit.exited", "map", session.getMap().getId());
    }

    /** Ends a quitting editor's session. */
    public void quit(Player player) {
        EditInstance session = session(player);
        if (session != null) {
            end(player, session);
        }
    }

    private void end(Player player, EditInstance session) {
        sessions.remove(player.getUniqueId());
        plugin.getPassage().allow(player);
        try {
            if (!session.isLoading()) {
                player.getInventory().clear();
                player.setItemOnCursor(null);
                player.resetPlayerTime();
                if (!plugin.getStashes().restore(player)) {
                    player.setGameMode(GameMode.SURVIVAL);
                    player.teleport(plugin.getMainSpawn().location());
                }
            }
        } finally {
            plugin.getPassage().done(player);
        }
        dispose(session);
    }

    /**
     * Removes the markers, clears the instance off the main thread, then frees its stretch. Only
     * the chunks loaded during the session are cleared: no others can hold its blocks, and
     * clearing a whole large area would generate every chunk of it.
     */
    private void dispose(EditInstance session) {
        World world = session.getWorld();
        Cuboid area = session.getArea();
        for (EditInstance.Placement placement : session.getPlacements()) {
            unmark(placement);
        }
        plugin.clearEntities(world, area);
        if (!plugin.getTdWorld().contains(world)) {
            return;
        }
        touchLoaded(session);
        Cuboid touched = session.touched();
        if (touched == null) {
            plugin.getTdWorld().release(session.getStartX(), session.getWidth());
            return;
        }
        plugin.getSchematics().clear(world, touched).whenComplete((ignored, error) -> Tasks.sync(() -> {
            if (error != null) {
                plugin.logSevere("Could not clear " + session.label() + "; its space stays reserved until restart.", error);
                return;
            }
            plugin.clearEntities(world, area);
            plugin.getTdWorld().release(session.getStartX(), session.getWidth());
        }));
    }

    /** Ends every session and gives every editor back their state. For plugin shutdown. */
    public void shutdown() {
        Tasks.cancel(ticker);
        for (Map.Entry<UUID, EditInstance> entry : new ArrayList<>(sessions.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            sessions.remove(entry.getKey());
            for (EditInstance.Placement placement : entry.getValue().getPlacements()) {
                unmark(placement);
            }
            if (player == null || entry.getValue().isLoading()) {
                continue;
            }
            try {
                player.getInventory().clear();
                player.resetPlayerTime();
                plugin.getPassage().allow(player);
                plugin.getStashes().restore(player);
            } catch (Throwable throwable) {
                plugin.logSevere("Could not restore editor " + player.getName() + " on shutdown", throwable);
            } finally {
                plugin.getPassage().done(player);
            }
        }
    }

    // ---- saving -------------------------------------------------------------------------

    /**
     * Writes the session to its map: the bounds' blocks to {@code map.schem}, and the name,
     * description, spawn, paths and placement spots to {@code config.yml}. With {@code thenExit}
     * the session ends once the map is written.
     */
    public void save(Player player, boolean thenExit) {
        EditInstance session = session(player);
        if (session == null) {
            messages().send(player, "edit.not-editing");
            return;
        }
        if (session.isSaving()) {
            return;
        }
        TDMap map = session.getMap();
        if (plugin.getMaps().get(map.getId()) != map) {
            messages().send(player, "map.unknown", "map", map.getId());
            exit(player);
            return;
        }
        Cuboid bounds = session.getBounds();
        if (bounds == null) {
            messages().send(player, "edit.saved-no-bounds", "map", map.getId());
            if (thenExit) {
                exit(player);
            }
            return;
        }
        int ox = bounds.minX();
        int oy = bounds.minY();
        int oz = bounds.minZ();
        int sx = bounds.sizeX();
        int sy = bounds.sizeY();
        int sz = bounds.sizeZ();
        Offset spawn = null;
        if (session.getSpawn() != null) {
            spawn = inside(player, session.getSpawn(), ox, oy, oz, sx, sy, sz, "The player spawn");
        }
        Map<String, MapPath> paths = new LinkedHashMap<>();
        for (EditInstance.EditPath edited : session.getPaths().values()) {
            MapPath path = new MapPath(edited.getId());
            convert(player, edited.getEntrances(), path.getEntrances(), ox, oy, oz, sx, sy, sz, "An entrance of path " + edited.getId());
            convert(player, edited.getPoints(), path.getPoints(), ox, oy, oz, sx, sy, sz, "A point of path " + edited.getId());
            convert(player, edited.getExits(), path.getExits(), ox, oy, oz, sx, sy, sz, "An exit of path " + edited.getId());
            if (!path.getEntrances().isEmpty() || !path.getPoints().isEmpty() || !path.getExits().isEmpty()) {
                paths.put(path.getId(), path);
            }
        }
        List<Offset> placements = new ArrayList<>();
        for (EditInstance.Placement placement : session.getPlacements()) {
            Offset at = inside(player, placement.getBlock(), ox, oy, oz, sx, sy, sz, "A placement block");
            if (at != null) {
                placements.add(at);
            }
        }
        Offset savedSpawn = spawn;
        session.setSaving(true);
        messages().send(player, "edit.saving", "map", map.getId());
        plugin.getSchematics().save(session.getWorld(), bounds, map.mapFile()).whenComplete((blocks, error) -> Tasks.sync(() -> {
            session.setSaving(false);
            if (error != null) {
                plugin.logSevere("Could not save the schematic of map " + map.getId(), error);
                messages().send(player, "general.error");
                return;
            }
            map.setSizeX(sx);
            map.setSizeY(sy);
            map.setSizeZ(sz);
            map.setSpawn(savedSpawn);
            map.setName(session.getName());
            map.setDescription(session.getDescription());
            map.getPaths().clear();
            map.getPaths().putAll(paths);
            map.getPlacements().clear();
            map.getPlacements().addAll(placements);
            map.setRevision(map.getRevision() + 1);
            try {
                map.save();
            } catch (IOException exception) {
                plugin.logSevere("Could not save map " + map.getId(), exception);
                messages().send(player, "general.error");
                return;
            }
            session.setDirty(false);
            messages().send(player, "edit.saved", "map", map.getId(), "blocks", blocks, "paths", paths.size(),
                    "placements", placements.size(), "state", map.isEnabled() ? "enabled" : "disabled");
            List<String> missing = map.missing();
            if (!missing.isEmpty()) {
                messages().send(player, "admin.not-ready", "map", map.getId(), "missing", String.join(", ", missing));
            }
            if (thenExit && sessions.get(player.getUniqueId()) == session) {
                exit(player);
            }
        }));
    }

    private void convert(Player player, List<Location> from, List<Offset> to, int ox, int oy, int oz,
                         int sx, int sy, int sz, String what) {
        for (Location location : from) {
            Offset at = inside(player, location, ox, oy, oz, sx, sy, sz, what);
            if (at != null) {
                to.add(at);
            }
        }
    }

    /**
     * {@code location} as an offset from the bounds' corner, or null after telling the editor it
     * lies outside. Points stand on top of blocks, so up to two blocks above the bounds count as
     * inside.
     */
    private Offset inside(Player player, Location location, int ox, int oy, int oz, int sx, int sy, int sz, String what) {
        Offset offset = Offset.of(location, ox, oy, oz);
        boolean in = offset.x() >= 0 && offset.z() >= 0 && offset.x() < sx && offset.z() < sz
                && offset.y() >= 0 && offset.y() < sy + 2;
        if (!in) {
            messages().send(player, "edit.outside-bounds", "what", what);
            return null;
        }
        return offset;
    }

    // ---- editing ------------------------------------------------------------------------

    /**
     * Sets selection corner 1 ({@code first}) or 2 to the block at {@code at}, for the wand and
     * {@code /tdpos1}/{@code /tdpos2}. False, with nothing changed, when the block is outside the
     * editor's instance or they are not editing.
     */
    public boolean setCorner(Player player, boolean first, Location at) {
        EditInstance session = session(player);
        if (session == null || session.isLoading() || at == null || !session.contains(at)) {
            return false;
        }
        Location block = at.getBlock().getLocation();
        if (first) {
            session.setPos1(block);
        } else {
            session.setPos2(block);
        }
        messages().send(player, "edit.wand-pos", "corner", first ? 1 : 2,
                "x", block.getBlockX(), "y", block.getBlockY(), "z", block.getBlockZ());
        if (session.getPos1() != null && session.getPos2() != null) {
            Cuboid box = Cuboid.of(session.getPos1(), session.getPos2());
            messages().send(player, "edit.selection", "sx", box.sizeX(), "sy", box.sizeY(), "sz", box.sizeZ(), "blocks", box.volume());
        }
        return true;
    }

    /** Makes the wand selection the map bounds. */
    public void setBounds(Player player) {
        EditInstance session = session(player);
        if (session == null) {
            return;
        }
        Location a = session.getPos1();
        Location b = session.getPos2();
        if (a == null || b == null) {
            messages().send(player, "edit.no-selection");
            return;
        }
        Cuboid box = Cuboid.of(a, b);
        session.setBounds(box);
        session.setDirty(true);
        messages().send(player, "edit.bounds-set", "sx", box.sizeX(), "sy", box.sizeY(), "sz", box.sizeZ());
    }

    public void setSpawn(Player player, Location here) {
        EditInstance session = session(player);
        if (session == null || !session.contains(here)) {
            return;
        }
        Location spot = Locations.centred(here);
        session.setSpawn(spot);
        session.setDirty(true);
        messages().send(player, "edit.spawn-set", "x", spot.getBlockX(), "y", spot.getBlockY(), "z", spot.getBlockZ());
    }

    public void setName(Player player, String name) {
        EditInstance session = session(player);
        if (session == null) {
            messages().send(player, "edit.not-editing");
            return;
        }
        session.setName(name);
        session.setDirty(true);
        messages().send(player, "edit.name-set", "name", gg.drak.tacotd.util.Text.raw(name));
    }

    public void setDescription(Player player, String description) {
        EditInstance session = session(player);
        if (session == null) {
            messages().send(player, "edit.not-editing");
            return;
        }
        session.setDescription(description);
        session.setDirty(true);
        messages().send(player, "edit.description-set", "description", gg.drak.tacotd.util.Text.raw(description));
    }

    // ---- paths --------------------------------------------------------------------------

    /** Makes {@code id} the current path, creating it when new. */
    public void selectPath(Player player, String id) {
        EditInstance session = session(player);
        if (session == null) {
            messages().send(player, "edit.not-editing");
            return;
        }
        if (!validPathId(id)) {
            messages().send(player, "edit.path-bad-id", "path", id);
            return;
        }
        boolean created = !session.getPaths().containsKey(id);
        session.setCurrentPath(id);
        session.path();
        if (created) {
            session.setDirty(true);
        }
        messages().send(player, created ? "edit.path-created" : "edit.path-selected", "path", id);
    }

    /** Switches to the path after the current one, in creation order. */
    public void nextPath(Player player) {
        EditInstance session = session(player);
        if (session == null) {
            return;
        }
        List<String> ids = new ArrayList<>(session.getPaths().keySet());
        if (ids.isEmpty()) {
            selectPath(player, session.getCurrentPath());
            return;
        }
        int index = ids.indexOf(session.getCurrentPath());
        String next = ids.get((index + 1) % ids.size());
        session.setCurrentPath(next);
        messages().send(player, "edit.path-selected", "path", next);
    }

    public void deletePath(Player player, String id) {
        EditInstance session = session(player);
        if (session == null) {
            messages().send(player, "edit.not-editing");
            return;
        }
        if (session.getPaths().remove(id) == null) {
            messages().send(player, "edit.path-unknown", "path", id);
            return;
        }
        session.setDirty(true);
        if (id.equals(session.getCurrentPath())) {
            session.setCurrentPath(session.getPaths().isEmpty() ? "main" : session.getPaths().keySet().iterator().next());
        }
        messages().send(player, "edit.path-deleted", "path", id);
    }

    /** Removes every point of the current path; its entrances and exits stay. */
    public void clearPoints(Player player) {
        EditInstance session = session(player);
        if (session == null) {
            return;
        }
        session.path().getPoints().clear();
        session.setDirty(true);
        messages().send(player, "edit.points-cleared", "path", session.getCurrentPath());
    }

    /** The walking spot on top of a clicked block. */
    private static Location top(Location block) {
        return block.getBlock().getLocation().add(0.5, 1, 0.5);
    }

    public void addPoint(Player player, Location block) {
        EditInstance session = session(player);
        if (session == null || !session.contains(block)) {
            return;
        }
        Location spot = top(block);
        List<Location> points = session.path().getPoints();
        points.add(spot);
        session.setDirty(true);
        messages().actionBar(player, "edit.point-added", "path", session.getCurrentPath(), "number", points.size(),
                "x", spot.getBlockX(), "y", spot.getBlockY(), "z", spot.getBlockZ());
    }

    public void removeLastPoint(Player player) {
        EditInstance session = session(player);
        if (session == null) {
            return;
        }
        List<Location> points = session.path().getPoints();
        if (points.isEmpty()) {
            messages().actionBar(player, "edit.point-none", "path", session.getCurrentPath());
            return;
        }
        points.remove(points.size() - 1);
        session.setDirty(true);
        messages().actionBar(player, "edit.point-removed", "path", session.getCurrentPath(), "number", points.size());
    }

    /** Adds an entrance ({@code entrance}) or exit to the current path, on top of {@code block}. */
    public void addEnd(Player player, Location block, boolean entrance) {
        EditInstance session = session(player);
        if (session == null || !session.contains(block)) {
            return;
        }
        Location spot = top(block);
        EditInstance.EditPath path = session.path();
        (entrance ? path.getEntrances() : path.getExits()).add(spot);
        session.setDirty(true);
        messages().send(player, entrance ? "edit.entrance-added" : "edit.exit-added", "path", path.getId(),
                "x", spot.getBlockX(), "y", spot.getBlockY(), "z", spot.getBlockZ());
    }

    /** Removes the entrance ({@code entrance}) or exit of any path nearest {@code aim}, within 3 blocks. */
    public void removeEnd(Player player, Location aim, boolean entrance) {
        EditInstance session = session(player);
        if (session == null) {
            return;
        }
        double best = 9D;
        List<Location> owner = null;
        Location found = null;
        String pathId = null;
        for (EditInstance.EditPath path : session.getPaths().values()) {
            List<Location> list = entrance ? path.getEntrances() : path.getExits();
            for (Location spot : list) {
                double distance = spot.distanceSquared(aim);
                if (distance <= best) {
                    best = distance;
                    owner = list;
                    found = spot;
                    pathId = path.getId();
                }
            }
        }
        if (owner == null) {
            messages().actionBar(player, "edit.end-none-near");
            return;
        }
        owner.remove(found);
        session.setDirty(true);
        messages().send(player, entrance ? "edit.entrance-removed" : "edit.exit-removed", "path", pathId);
    }

    // ---- placement blocks ---------------------------------------------------------------

    /** Records a placement spot at {@code block}; no block is ever placed there. */
    public void addPlacement(Player player, Location block) {
        EditInstance session = session(player);
        if (session == null) {
            return;
        }
        if (!session.contains(block)) {
            messages().actionBar(player, "edit.outside");
            return;
        }
        if (session.nearestPlacement(block.getBlock().getLocation().add(0.5, 0.5, 0.5), 0.1) != null) {
            messages().actionBar(player, "edit.placement-exists");
            return;
        }
        EditInstance.Placement placement = new EditInstance.Placement(block);
        session.getPlacements().add(placement);
        session.setDirty(true);
        mark(session, placement);
        messages().actionBar(player, "edit.placement-added", "count", session.getPlacements().size());
    }

    public void removePlacement(Player player, EditInstance.Placement placement) {
        EditInstance session = session(player);
        if (session == null || !session.getPlacements().remove(placement)) {
            return;
        }
        unmark(placement);
        session.setDirty(true);
        messages().actionBar(player, "edit.placement-removed", "count", session.getPlacements().size());
    }

    /** Teleports the editor within their instance. */
    public void teleport(Player player, Location target) {
        EditInstance session = session(player);
        if (session == null || target == null || !session.contains(target)) {
            return;
        }
        player.teleport(target);
    }

    // ---- markers ------------------------------------------------------------------------

    /** Shows a placement spot as a thin glowing pad on the floor of its block. */
    private void mark(EditInstance session, EditInstance.Placement placement) {
        World world = session.getWorld();
        BlockDisplay pad = world.spawn(placement.getBlock().clone(), BlockDisplay.class, display -> {
            display.setBlock(Material.LIGHT_BLUE_STAINED_GLASS.createBlockData());
            display.setTransformation(new Transformation(new Vector3f(0.05F, 0F, 0.05F), new AxisAngle4f(),
                    new Vector3f(0.9F, 0.12F, 0.9F), new AxisAngle4f()));
            display.setGlowing(true);
            display.setGlowColorOverride(Color.fromRGB(0x4DD2FF));
            tag(display);
        });
        placement.getMarkers().add(pad.getUniqueId());
    }

    private static void tag(Entity entity) {
        entity.setPersistent(false);
        entity.getPersistentDataContainer().set(EditTools.MARKER_KEY, PersistentDataType.BYTE, (byte) 1);
    }

    private static void unmark(EditInstance.Placement placement) {
        for (UUID uuid : placement.getMarkers()) {
            Entity entity = Bukkit.getEntity(uuid);
            if (entity != null) {
                entity.remove();
            }
        }
        placement.getMarkers().clear();
    }

    // ---- display ------------------------------------------------------------------------

    private static final Particle.DustOptions BOUNDS = new Particle.DustOptions(Color.fromRGB(0xD65CFF), 1.2F);
    private static final Particle.DustOptions SELECTION = new Particle.DustOptions(Color.fromRGB(0xFFC94D), 1.0F);
    private static final Particle.DustOptions SPAWN = new Particle.DustOptions(Color.fromRGB(0x4DFF88), 1.4F);
    private static final Particle.DustOptions ENTRANCE = new Particle.DustOptions(Color.fromRGB(0x55FF55), 1.6F);
    private static final Particle.DustOptions EXIT = new Particle.DustOptions(Color.fromRGB(0xFF5555), 1.6F);
    private static final int[] PATH_COLOURS = {0xFFE14D, 0xFF8C1A, 0x4DD2FF, 0xFF4DD2, 0xA6FF4D, 0xFFFFFF};
    /** Particles are only drawn this close to the editor. */
    private static final double VIEW = 48;

    /** Draws each editor's bounds, selection, spawn and paths, and shows their status. */
    private void tick() {
        for (Map.Entry<UUID, EditInstance> entry : sessions.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            EditInstance session = entry.getValue();
            if (player == null || session.isLoading() || !player.getWorld().equals(session.getWorld())) {
                continue;
            }
            if (session.getBounds() != null) {
                outline(player, session.getBounds(), BOUNDS);
            }
            if (session.getPos1() != null && session.getPos2() != null) {
                outline(player, Cuboid.of(session.getPos1(), session.getPos2()), SELECTION);
            }
            ring(player, session.getSpawn(), SPAWN, 0.5);
            int index = 0;
            for (Iterator<EditInstance.EditPath> it = session.getPaths().values().iterator(); it.hasNext(); index++) {
                EditInstance.EditPath path = it.next();
                boolean current = path.getId().equals(session.getCurrentPath());
                drawPath(player, path, PATH_COLOURS[index % PATH_COLOURS.length], current);
            }
            EditInstance.EditPath path = session.getPaths().get(session.getCurrentPath());
            messages().actionBar(player, session.isDirty() ? "edit.status-unsaved" : "edit.status",
                    "map", session.getMap().getId(), "path", session.getCurrentPath(),
                    "points", path == null ? 0 : path.getPoints().size(),
                    "entrances", path == null ? 0 : path.getEntrances().size(),
                    "exits", path == null ? 0 : path.getExits().size(),
                    "placements", session.getPlacements().size());
        }
    }

    /** Lines from every entrance through the points to every exit, with rings on the ends. */
    private static void drawPath(Player player, EditInstance.EditPath path, int colour, boolean current) {
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(colour), current ? 1.3F : 0.8F);
        List<Location> points = path.getPoints();
        for (Location entrance : path.getEntrances()) {
            ring(player, entrance, ENTRANCE, current ? 0.6 : 0.4);
            line(player, entrance, points.isEmpty() ? null : points.get(0), dust);
        }
        for (int i = 0; i + 1 < points.size(); i++) {
            line(player, points.get(i), points.get(i + 1), dust);
        }
        for (Location point : points) {
            dot(player, point.clone().add(0, 0.15, 0), dust);
        }
        Location last = points.isEmpty() ? null : points.get(points.size() - 1);
        for (Location exit : path.getExits()) {
            ring(player, exit, EXIT, current ? 0.6 : 0.4);
            if (last != null) {
                line(player, last, exit, dust);
            }
        }
    }

    private static void line(Player player, Location from, Location to, Particle.DustOptions dust) {
        if (from == null || to == null) {
            return;
        }
        double length = from.distance(to);
        double step = Math.max(0.5, length / 96D);
        for (double t = 0; t <= length; t += step) {
            double f = length == 0 ? 0 : t / length;
            dot(player, new Location(from.getWorld(),
                    from.getX() + (to.getX() - from.getX()) * f,
                    from.getY() + (to.getY() - from.getY()) * f + 0.15,
                    from.getZ() + (to.getZ() - from.getZ()) * f), dust);
        }
    }

    private static void dot(Player player, Location at, Particle.DustOptions dust) {
        if (at.distanceSquared(player.getLocation()) <= VIEW * VIEW) {
            player.spawnParticle(Particle.DUST, at.getX(), at.getY(), at.getZ(), 1, 0, 0, 0, 0, dust);
        }
    }

    private static void ring(Player player, Location location, Particle.DustOptions dust, double radius) {
        if (location == null || !location.getWorld().equals(player.getWorld())
                || location.distanceSquared(player.getLocation()) > VIEW * VIEW) {
            return;
        }
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * 2 * i / 10;
            player.spawnParticle(Particle.DUST, location.getX() + Math.cos(angle) * radius, location.getY() + 0.1,
                    location.getZ() + Math.sin(angle) * radius, 1, 0, 0, 0, 0, dust);
        }
    }

    /** The box's twelve edges, one particle per block (or fewer for big boxes), near the player only. */
    private static void outline(Player player, Cuboid box, Particle.DustOptions dust) {
        double x1 = box.minX();
        double y1 = box.minY();
        double z1 = box.minZ();
        double x2 = box.maxX() + 1;
        double y2 = box.maxY() + 1;
        double z2 = box.maxZ() + 1;
        double step = Math.max(1, Math.max(box.sizeX(), Math.max(box.sizeY(), box.sizeZ())) / 64.0);
        Location eye = player.getLocation();
        double[][] corners = {{x1, y1, z1}, {x2, y1, z1}, {x1, y2, z1}, {x2, y2, z1},
                {x1, y1, z2}, {x2, y1, z2}, {x1, y2, z2}, {x2, y2, z2}};
        int[][] edges = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] edge : edges) {
            double[] a = corners[edge[0]];
            double[] b = corners[edge[1]];
            double length = Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]) + Math.abs(b[2] - a[2]);
            for (double t = 0; t <= length; t += step) {
                double f = length == 0 ? 0 : t / length;
                double x = a[0] + (b[0] - a[0]) * f;
                double y = a[1] + (b[1] - a[1]) * f;
                double z = a[2] + (b[2] - a[2]) * f;
                double dx = x - eye.getX();
                double dy = y - eye.getY();
                double dz = z - eye.getZ();
                if (dx * dx + dy * dy + dz * dz <= VIEW * VIEW) {
                    player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust);
                }
            }
        }
    }
}
