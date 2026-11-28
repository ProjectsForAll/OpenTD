package gg.drak.tacotd.enemy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import lombok.Getter;

/**
 * One wave: groups of enemies, each sent along a path at its own pace, and the money paid out
 * when the wave is cleared.
 *
 * <p>A group is written as one line in {@code waves.yml}:
 * {@code <enemy> x<count> (every <ms>ms) (after <ms>ms) (path <id>)}, for example
 * {@code "grunt x10 every 800ms"} or {@code "tank x1 after 5000ms path north"}. {@code every}
 * is the gap between two enemies of the group (default 1000ms), {@code after} the delay from the
 * wave's start to the group's first enemy (default 0), and {@code path} the path they walk
 * (default: the map's complete paths in turn).
 */
@Getter
public final class Wave {
    private final List<Group> groups;
    private final int bonus;

    public Wave(List<Group> groups, int bonus) {
        this.groups = Collections.unmodifiableList(new ArrayList<>(groups));
        this.bonus = bonus;
    }

    /** One group of a wave. */
    @lombok.Value
    @lombok.experimental.Accessors(fluent = true)
    public static final class Group {
        private final String enemy;
        private final int count;
        private final long every;
        private final long after;
        /** Empty for every complete path in turn. */
        private final String path;

        /** The group written on {@code line}, or null when it cannot be read. */
        public static Group parse(String line) {
            if (line == null || line.isBlank()) {
                return null;
            }
            String[] tokens = line.trim().split("\\s+");
            String enemy = tokens[0].toLowerCase(Locale.ROOT);
            int count = 1;
            long every = 1000L;
            long after = 0L;
            String path = "";
            try {
                for (int i = 1; i < tokens.length; i++) {
                    String token = tokens[i].toLowerCase(Locale.ROOT);
                    if (token.startsWith("x") && token.length() > 1) {
                        count = Integer.parseInt(token.substring(1));
                    } else if (token.equals("every") && i + 1 < tokens.length) {
                        every = millis(tokens[++i]);
                    } else if (token.equals("after") && i + 1 < tokens.length) {
                        after = millis(tokens[++i]);
                    } else if (token.equals("path") && i + 1 < tokens.length) {
                        path = tokens[++i];
                    } else {
                        return null;
                    }
                }
            } catch (NumberFormatException exception) {
                return null;
            }
            return new Group(enemy, Math.max(1, count), Math.max(50L, every), Math.max(0L, after), path);
        }

        private static long millis(String token) {
            String lower = token.toLowerCase(Locale.ROOT);
            if (lower.endsWith("ms")) {
                return Long.parseLong(lower.substring(0, lower.length() - 2));
            }
            if (lower.endsWith("s")) {
                return Math.round(Double.parseDouble(lower.substring(0, lower.length() - 1)) * 1000D);
            }
            return Long.parseLong(lower);
        }
    }
}
