package gg.drak.opentd.arena;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * How a game plays its map's wave set.
 *
 * <ul>
 *   <li>{@link #NORMAL}: the set as written. The game is won after its last wave, unless the set
 *       itself is {@code endless}.</li>
 *   <li>{@link #INFINITE}: the set always plays endless. After its last wave that wave repeats,
 *       with enemy health raised by the set's {@code endless-health-step} per repeat, until every
 *       life is lost.</li>
 * </ul>
 */
public enum GameType {
    NORMAL,
    INFINITE;

    /** The lowercase name players type and see. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The type named {@code id}, ignoring case, or null when there is none. */
    public static GameType parse(String id) {
        if (id == null) {
            return null;
        }
        for (GameType type : values()) {
            if (type.id().equalsIgnoreCase(id.trim())) {
                return type;
            }
        }
        return null;
    }

    /** Every type's id, for tab completion and messages. */
    public static List<String> ids() {
        List<String> ids = new ArrayList<>();
        for (GameType type : values()) {
            ids.add(type.id());
        }
        return ids;
    }
}
