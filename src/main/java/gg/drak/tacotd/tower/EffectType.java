package gg.drak.tacotd.tower;

import gg.drak.tacotd.enemy.EnemyType;
import java.util.Locale;

/** Which enemies a tower affects: its targets and, for splash, what its splash hits. */
public enum EffectType {
    ALL,
    GROUND,
    AIR,
    /** Only enemies with the {@code BOSS} modifier. */
    BOSS,
    /** Every enemy without the {@code BOSS} modifier. */
    NON_BOSS;

    public boolean matches(EnemyType enemy) {
        switch (this) {
            case GROUND:
                return !enemy.isAir();
            case AIR:
                return enemy.isAir();
            case BOSS:
                return enemy.hasModifier("BOSS");
            case NON_BOSS:
                return !enemy.hasModifier("BOSS");
            case ALL:
            default:
                return true;
        }
    }

    public static EffectType parse(String text) {
        if (text != null) {
            try {
                return valueOf(text.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException ignored) {
                // Falls through to the default.
            }
        }
        return ALL;
    }
}
