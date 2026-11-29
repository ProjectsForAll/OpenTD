package gg.drak.opentd.tower;

import java.util.Locale;

/** How a tower's shot lands: on its target only, or on everything near the target. */
public enum HitType {
    PURE_DAMAGE,
    SPLASH;

    public static HitType parse(String text) {
        if (text != null) {
            try {
                return valueOf(text.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Falls through to the default.
            }
        }
        return PURE_DAMAGE;
    }
}
