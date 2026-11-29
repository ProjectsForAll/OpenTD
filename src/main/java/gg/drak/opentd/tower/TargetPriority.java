package gg.drak.opentd.tower;

import java.util.Locale;

/** Which enemy in range a tower shoots. */
public enum TargetPriority {
    /** The one closest to its exit. */
    FIRST,
    /** The one furthest from its exit. */
    LAST,
    /** The one with the most health left. */
    STRONG,
    /** The one with the least health left. */
    WEAK,
    /** The one nearest the tower. */
    CLOSE;

    public TargetPriority next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public static TargetPriority parse(String text) {
        if (text != null) {
            try {
                return valueOf(text.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Falls through to the default.
            }
        }
        return FIRST;
    }
}
