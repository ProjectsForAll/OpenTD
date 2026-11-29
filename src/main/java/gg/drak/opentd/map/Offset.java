package gg.drak.opentd.map;

import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * A position inside a map, relative to the map's lowest corner, so it holds wherever
 * the map is pasted. Stored as {@code x;y;z;yaw;pitch}.
 */
@lombok.Value
@lombok.experimental.Accessors(fluent = true)
public final class Offset {
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;

    /** {@code location} relative to the corner at {@code originX}/{@code originY}/{@code originZ}. */
    public static Offset of(Location location, int originX, int originY, int originZ) {
        return new Offset(location.getX() - originX, location.getY() - originY, location.getZ() - originZ,
                location.getYaw(), location.getPitch());
    }

    /** The world position of this offset for a map whose lowest corner is at the given point. */
    public Location at(World world, int originX, int originY, int originZ) {
        return new Location(world, originX + x, originY + y, originZ + z, yaw, pitch);
    }

    public int blockX() {
        return (int) Math.floor(x);
    }

    public int blockY() {
        return (int) Math.floor(y);
    }

    public int blockZ() {
        return (int) Math.floor(z);
    }

    /** Whether this offset lies inside a map of the given size. */
    public boolean inside(int sizeX, int sizeY, int sizeZ) {
        return x >= 0 && y >= 0 && z >= 0 && x < sizeX && y < sizeY && z < sizeZ;
    }

    public String write() {
        return String.format(Locale.ROOT, "%.3f;%.3f;%.3f;%.2f;%.2f", x, y, z, yaw, pitch);
    }

    /** The stored offset, or null when blank or malformed. */
    public static Offset read(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String[] parts = text.split(";");
        if (parts.length < 3) {
            return null;
        }
        try {
            return new Offset(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]),
                    parts.length > 3 ? Float.parseFloat(parts[3]) : 0F, parts.length > 4 ? Float.parseFloat(parts[4]) : 0F);
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
