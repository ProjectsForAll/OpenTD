package gg.drak.tacotd.map;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;

/**
 * One enemy route through a map, named by its path id. Enemies of this path come out of one of
 * its entrances, walk its points in order, and leave through the exit nearest the last point.
 * Every position is an {@link Offset} from the map's lowest corner, at the height enemies walk
 * at (the top of the block that was clicked).
 */
@Getter
public final class MapPath {
    private final String id;
    private final List<Offset> entrances = new ArrayList<>();
    private final List<Offset> points = new ArrayList<>();
    private final List<Offset> exits = new ArrayList<>();

    public MapPath(String id) {
        this.id = id;
    }

    /** Whether enemies can use this path: it needs somewhere to come in and somewhere to leave. */
    public boolean isComplete() {
        return !entrances.isEmpty() && !exits.isEmpty();
    }

    /**
     * The full route from {@code entrance} through every point to the exit nearest the last
     * point (or nearest the entrance when there are no points).
     */
    public List<Offset> route(Offset entrance) {
        List<Offset> out = new ArrayList<>(points.size() + 2);
        out.add(entrance);
        out.addAll(points);
        Offset last = out.get(out.size() - 1);
        Offset exit = null;
        double best = Double.MAX_VALUE;
        for (Offset candidate : exits) {
            double distance = squared(last, candidate);
            if (distance < best) {
                best = distance;
                exit = candidate;
            }
        }
        if (exit != null) {
            out.add(exit);
        }
        return out;
    }

    private static double squared(Offset a, Offset b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        double dz = a.z() - b.z();
        return dx * dx + dy * dy + dz * dz;
    }

    public MapPath copy() {
        MapPath copy = new MapPath(id);
        copy.entrances.addAll(entrances);
        copy.points.addAll(points);
        copy.exits.addAll(exits);
        return copy;
    }
}
