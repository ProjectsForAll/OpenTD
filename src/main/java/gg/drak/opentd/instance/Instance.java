package gg.drak.opentd.instance;

import gg.drak.opentd.util.Cuboid;
import lombok.Getter;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * A part of the OpenTD world dedicated to one map being played or edited: a stretch of X held
 * from the world's allocator, the area inside it players stay in, and the point the map has (or
 * will have) its lowest corner at.
 *
 * <p>Everything the instance changed is cleared when it ends, and only then is the stretch
 * handed back, so the next instance always starts on empty space.
 */
@Getter
public abstract class Instance {
    private static int counter;

    private final int number;
    private final World world;
    /** The first X of the stretch held for this instance. */
    private final int startX;
    /** The width of the stretch, gap included, as handed out by the allocator. */
    private final int width;
    /** Where the instance's players stay, at full world height. */
    private final Cuboid area;
    private final int originX;
    private final int originY;
    private final int originZ;

    protected Instance(World world, int startX, int width, Cuboid area, int originX, int originY, int originZ) {
        this.number = ++counter;
        this.world = world;
        this.startX = startX;
        this.width = width;
        this.area = area;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
    }

    public boolean contains(Location location) {
        return area.contains(location);
    }

    /** A short name for admin listings, such as {@code game#3 taco-valley}. */
    public abstract String label();
}
