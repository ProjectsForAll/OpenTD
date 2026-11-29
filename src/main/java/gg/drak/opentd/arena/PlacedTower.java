package gg.drak.opentd.arena;

import gg.drak.opentd.tower.TargetPriority;
import gg.drak.opentd.tower.TowerType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;

/** A tower standing on one placement spot of a game. */
@Getter
@Setter
public final class PlacedTower {
    private final int spot;
    /** The placement block: the structure's height 0. */
    private final Location base;
    private TowerType type;
    private TargetPriority priority;
    /** Money spent on it, buying and upgrading, for the sell price. */
    private int spent;
    private long nextShot;
    /** The item display drawing its head; null when the shooter is a plain block. */
    private UUID head;
    /** The invisible guardian that draws the shot beam; null when beams are off. */
    private UUID beamer;
    /** Tick the beam is switched off again. */
    private long beamOffTick;
    /** What its blocks replaced, restored when it is sold or upgraded. */
    private final Map<Location, BlockData> replaced = new LinkedHashMap<>();

    PlacedTower(int spot, Location base, TowerType type, int spent) {
        this.spot = spot;
        this.base = base;
        this.type = type;
        this.priority = type.getPriority();
        this.spent = spent;
    }

    /** The centre of the shooting head. */
    public Location shooter() {
        return base.clone().add(0.5, type.shooterHeight() + 0.5, 0.5);
    }
}
