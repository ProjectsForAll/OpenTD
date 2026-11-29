package gg.drak.opentd.arena;

import gg.drak.opentd.enemy.EnemyType;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;

/**
 * One enemy walking a route in a game. Its health is OpenTD's own number, not the entity's:
 * the entity takes no vanilla damage and only shows where the enemy is.
 *
 * <p>Enemies do not pathfind. They move a set distance along their route every tick (entrance,
 * the path's points, exit), so they follow the editor's path exactly whatever the terrain.
 */
@Getter
public final class Enemy {
    private final EnemyType type;
    private final LivingEntity entity;
    private final List<Location> route;
    /** Distance along the route at the start of each point. */
    private final double[] starts;
    private final double length;
    private final double maxHealth;
    /** The path it walks, for children spawned where it dies. */
    private final String pathId;

    @Setter
    private double health;
    /** Blocks walked along the route. */
    @Setter
    private double travelled;
    private long slowUntil;
    private double slowFactor = 1D;
    private final List<Dot> dots = new ArrayList<>();
    @Setter
    private boolean gone;

    Enemy(EnemyType type, LivingEntity entity, List<Location> route, double maxHealth, String pathId, double travelled) {
        this.type = type;
        this.entity = entity;
        this.route = route;
        this.starts = new double[route.size()];
        double total = 0;
        for (int i = 1; i < route.size(); i++) {
            total += route.get(i - 1).distance(route.get(i));
            starts[i] = total;
        }
        this.length = total;
        this.maxHealth = maxHealth;
        this.health = maxHealth;
        this.pathId = pathId;
        this.travelled = travelled;
    }

    /** Blocks left to the exit; smaller is further along. */
    public double remaining() {
        return length - travelled;
    }

    public boolean reachedExit() {
        return travelled >= length;
    }

    /** Where it stands after walking {@code distance} blocks, facing along the route. */
    public Location at(double distance) {
        if (route.size() == 1) {
            return route.get(0).clone();
        }
        double d = Math.max(0, Math.min(length, distance));
        int segment = 0;
        while (segment + 2 < route.size() && starts[segment + 1] <= d) {
            segment++;
        }
        Location from = route.get(segment);
        Location to = route.get(segment + 1);
        double span = starts[segment + 1] - starts[segment];
        double f = span <= 0 ? 1 : (d - starts[segment]) / span;
        Location out = new Location(from.getWorld(),
                from.getX() + (to.getX() - from.getX()) * f,
                from.getY() + (to.getY() - from.getY()) * f,
                from.getZ() + (to.getZ() - from.getZ()) * f);
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        if (dx != 0 || dz != 0) {
            out.setYaw((float) Math.toDegrees(Math.atan2(-dx, dz)));
        }
        return out;
    }

    public Location position() {
        return at(travelled);
    }

    /** Its speed right now, in blocks per second, with any slow applied. */
    public double speed(long now) {
        return type.getSpeed() * (now < slowUntil ? slowFactor : 1D);
    }

    /** Slows it to {@code 1 - percent} of its speed until {@code until}; the strongest slow wins. */
    public void slow(double percent, long until, long now) {
        double factor = 1D - percent;
        if (now >= slowUntil || factor < slowFactor) {
            slowFactor = factor;
        }
        slowUntil = Math.max(slowUntil, until);
    }

    /** Damage over time: the first pulse lands now, then one every {@code rate} ms for {@code total} ms. */
    public void addDot(double damage, long rate, long now, long total) {
        dots.add(new Dot(damage, rate, now, now + total));
    }

    /** The damage of every pulse due by {@code now}, dropping finished ones. */
    public double pulses(long now) {
        double damage = 0;
        for (Iterator<Dot> it = dots.iterator(); it.hasNext(); ) {
            Dot dot = it.next();
            while (dot.next <= now && dot.next <= dot.end) {
                damage += dot.damage;
                dot.next += dot.rate;
            }
            if (dot.next > dot.end) {
                it.remove();
            }
        }
        return damage;
    }

    /** Damage over time: {@code damage} every {@code rate} ms until {@code end}. */
    private static final class Dot {
        private final double damage;
        private final long rate;
        private long next;
        private final long end;

        private Dot(double damage, long rate, long next, long end) {
            this.damage = damage;
            this.rate = rate;
            this.next = next;
            this.end = end;
        }
    }
}
