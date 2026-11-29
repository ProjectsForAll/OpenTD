package gg.drak.opentd.enemy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Getter;

/**
 * The waves a map plays, from {@code sets.<id>} in {@code waves.yml}. After the last wave the
 * game is won, unless the set is {@code endless}: then the last wave repeats with every enemy's
 * health raised by {@code endless-health-step} per repeat.
 */
@Getter
public final class WaveSet {
    private final String id;
    private final List<Wave> waves;
    private final boolean endless;
    private final double endlessHealthStep;

    public WaveSet(String id, List<Wave> waves, boolean endless, double endlessHealthStep) {
        this.id = id;
        this.waves = Collections.unmodifiableList(new ArrayList<>(waves));
        this.endless = endless;
        this.endlessHealthStep = endlessHealthStep;
    }

    /** This set with the same waves, played endless; this set itself when it already is. */
    public WaveSet asEndless() {
        return endless ? this : new WaveSet(id, waves, true, endlessHealthStep);
    }

    /** The wave numbered {@code number} (1-based), or null past the end of a set that is not endless. */
    public Wave wave(int number) {
        if (waves.isEmpty() || number < 1) {
            return null;
        }
        if (number <= waves.size()) {
            return waves.get(number - 1);
        }
        return endless ? waves.get(waves.size() - 1) : null;
    }

    /** The health multiplier for wave {@code number}: 1 until the set runs out, then rising. */
    public double healthMultiplier(int number) {
        int past = number - waves.size();
        return past <= 0 ? 1D : 1D + endlessHealthStep * past;
    }

    /** The number of waves that win the game; 0 for endless. */
    public int winningWave() {
        return endless ? 0 : waves.size();
    }
}
