package gg.drak.tacotd.util;

import java.util.Locale;
import lombok.experimental.UtilityClass;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** Locations stored as {@code world;x;y;z;yaw;pitch} strings in config and data files. */
@UtilityClass
public class Locations {
    public static String write(Location location) {
        if (location == null || location.getWorld() == null) {
            return "";
        }
        return String.format(Locale.ROOT, "%s;%.3f;%.3f;%.3f;%.2f;%.2f",
                location.getWorld().getName(), location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch());
    }

    /** The stored location, or null when blank, malformed, or in a world that is not loaded. */
    public static Location read(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String[] parts = text.split(";");
        if (parts.length < 4) {
            return null;
        }
        World world = Bukkit.getWorld(parts[0]);
        if (world == null) {
            return null;
        }
        try {
            double x = Double.parseDouble(parts[1]);
            double y = Double.parseDouble(parts[2]);
            double z = Double.parseDouble(parts[3]);
            float yaw = parts.length > 4 ? Float.parseFloat(parts[4]) : 0F;
            float pitch = parts.length > 5 ? Float.parseFloat(parts[5]) : 0F;
            return new Location(world, x, y, z, yaw, pitch);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /** The world name of a stored location, readable even while that world is unloaded. */
    public static String worldOf(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        int split = text.indexOf(';');
        return split < 0 ? null : text.substring(0, split);
    }

    /**
     * A stored location moved into {@code world} and shifted {@code dx}/{@code dz} blocks,
     * worked out from the text, so the source world need not be loaded. Blank or malformed
     * text is returned unchanged.
     */
    public static String moved(String text, String world, double dx, double dz) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String[] parts = text.split(";");
        if (parts.length < 4) {
            return text;
        }
        try {
            double x = Double.parseDouble(parts[1]) + dx;
            double y = Double.parseDouble(parts[2]);
            double z = Double.parseDouble(parts[3]) + dz;
            float yaw = parts.length > 4 ? Float.parseFloat(parts[4]) : 0F;
            float pitch = parts.length > 5 ? Float.parseFloat(parts[5]) : 0F;
            return String.format(Locale.ROOT, "%s;%.3f;%.3f;%.3f;%.2f;%.2f", world, x, y, z, yaw, pitch);
        } catch (NumberFormatException exception) {
            return text;
        }
    }

    /** The block centre with the given rotation, used for spawn points set by players. */
    public static Location centred(Location location) {
        Location out = location.getBlock().getLocation().add(0.5, 0, 0.5);
        out.setYaw(Math.round(location.getYaw() / 45F) * 45F);
        out.setPitch(0F);
        return out;
    }
}
