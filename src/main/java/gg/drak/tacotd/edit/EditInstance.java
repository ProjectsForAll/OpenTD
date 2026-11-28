package gg.drak.tacotd.edit;

import gg.drak.tacotd.instance.Instance;
import gg.drak.tacotd.map.TDMap;
import gg.drak.tacotd.util.Cuboid;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * One admin building one map. The map's saved schematic, if it has one, is pasted into the
 * instance; the editor builds in creative anywhere inside the instance's {@link #getArea area}
 * and picks the part that is the map with the wand.
 *
 * <p>The spawn, paths and placement spots are held as world locations while editing and only
 * turned into offsets from the bounds' lowest corner on save, so the bounds can be moved or
 * resized freely. The name and description are drafts too. Nothing reaches the map until it is
 * saved.
 */
@Getter
public final class EditInstance extends Instance {
    private final UUID editor;
    private final TDMap map;

    /** The part of the area saved as the map; null until one is set. */
    @Setter
    private Cuboid bounds;
    @Setter
    private Location spawn;
    /** Paths by id, in the order they were made. */
    private final Map<String, EditPath> paths = new LinkedHashMap<>();
    /** The path the path, entrance and exit tools work on. */
    @Setter
    private String currentPath = "main";
    private final List<Placement> placements = new ArrayList<>();

    @Setter
    private String name;
    @Setter
    private String description;

    @Setter
    private Location pos1;
    @Setter
    private Location pos2;

    /** The map is still being pasted, so the editor is not in yet. */
    @Setter
    private boolean loading = true;
    /** Changes not saved to the map yet. */
    @Setter
    private boolean dirty;
    /** A save is writing the map, so another cannot start. */
    @Setter
    private boolean saving;

    /**
     * The chunk box, in chunk coordinates, of every chunk of the area that has been loaded
     * while the session existed; empty while {@code minChunkX > maxChunkX}. Blocks can only have
     * been changed in loaded chunks, so this is all that needs clearing at the end.
     */
    @Getter(lombok.AccessLevel.NONE)
    private int minChunkX = Integer.MAX_VALUE;
    @Getter(lombok.AccessLevel.NONE)
    private int minChunkZ = Integer.MAX_VALUE;
    @Getter(lombok.AccessLevel.NONE)
    private int maxChunkX = Integer.MIN_VALUE;
    @Getter(lombok.AccessLevel.NONE)
    private int maxChunkZ = Integer.MIN_VALUE;

    EditInstance(World world, int startX, int width, Cuboid area, int originX, int originY, int originZ,
                 UUID editor, TDMap map) {
        super(world, startX, width, area, originX, originY, originZ);
        this.editor = editor;
        this.map = map;
        this.name = map.getName();
        this.description = map.getDescription();
    }

    /** The current path, made empty if it does not exist yet. */
    public EditPath path() {
        return paths.computeIfAbsent(currentPath, EditPath::new);
    }

    /** Where the editor is put: the spawn point, else above the middle of the bounds or the area. */
    public Location viewpoint(int editHeight) {
        if (spawn != null) {
            return spawn.clone();
        }
        Cuboid box = bounds != null ? bounds : getArea();
        double x = (box.minX() + box.maxX() + 1) / 2.0;
        double z = (box.minZ() + box.maxZ() + 1) / 2.0;
        double y = bounds != null ? bounds.maxY() + 2 : editHeight;
        return new Location(getWorld(), x, y, z, -90F, 0F);
    }

    /** Records that the chunk at {@code chunkX}/{@code chunkZ} was loaded, if it overlaps the area. */
    public synchronized void touchChunk(int chunkX, int chunkZ) {
        Cuboid area = getArea();
        if (chunkX < area.minX() >> 4 || chunkX > area.maxX() >> 4
                || chunkZ < area.minZ() >> 4 || chunkZ > area.maxZ() >> 4) {
            return;
        }
        minChunkX = Math.min(minChunkX, chunkX);
        minChunkZ = Math.min(minChunkZ, chunkZ);
        maxChunkX = Math.max(maxChunkX, chunkX);
        maxChunkZ = Math.max(maxChunkZ, chunkZ);
    }

    /** Records every chunk overlapping {@code box}. */
    public void touch(Cuboid box) {
        touchChunk(box.minX() >> 4, box.minZ() >> 4);
        touchChunk(box.maxX() >> 4, box.maxZ() >> 4);
    }

    /** The part of the area inside the touched chunks: what has to be cleared. Null when none was. */
    public synchronized Cuboid touched() {
        if (minChunkX > maxChunkX) {
            return null;
        }
        Cuboid area = getArea();
        return new Cuboid(area.world(),
                Math.max(area.minX(), minChunkX << 4), area.minY(), Math.max(area.minZ(), minChunkZ << 4),
                Math.min(area.maxX(), (maxChunkX << 4) + 15), area.maxY(), Math.min(area.maxZ(), (maxChunkZ << 4) + 15));
    }

    /** The placement spot nearest {@code location}, within {@code reach} blocks; null when none is. */
    public Placement nearestPlacement(Location location, double reach) {
        Placement best = null;
        double bestDistance = reach * reach;
        for (Placement placement : placements) {
            double distance = placement.centre().distanceSquared(location);
            if (distance <= bestDistance) {
                best = placement;
                bestDistance = distance;
            }
        }
        return best;
    }

    @Override
    public String label() {
        return "edit#" + getNumber() + " " + map.getId();
    }

    /** A path being edited: world locations of its entrances, points and exits. */
    @Getter
    public static final class EditPath {
        private final String id;
        private final List<Location> entrances = new ArrayList<>();
        private final List<Location> points = new ArrayList<>();
        private final List<Location> exits = new ArrayList<>();

        EditPath(String id) {
            this.id = id;
        }
    }

    /** A placement spot in the edit instance, with the display entities that mark it. */
    @Getter
    public static final class Placement {
        private final Location block;
        private final List<UUID> markers = new ArrayList<>();

        Placement(Location block) {
            this.block = block.getBlock().getLocation();
        }

        public Location centre() {
            return block.clone().add(0.5, 0.5, 0.5);
        }
    }
}
