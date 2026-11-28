package gg.drak.tacotd.map;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * A tower defense map: its FastAsyncWorldEdit schematic ({@code map.schem}) and its
 * {@code config.yml} of name, description, settings, player spawn, enemy paths and tower
 * placement spots. Maps are built and changed in edit sessions and only ever played in an
 * arena instance pasted for that game.
 *
 * <p>Every position is an {@link Offset} from the map's lowest corner, so it holds wherever the
 * map is pasted.
 */
@Getter
@Setter
public final class TDMap {
    public static final String CONFIG_FILE = "config.yml";
    public static final String MAP_FILE = "map.schem";

    private final String id;
    private final File folder;

    /** MiniMessage. */
    private String name;
    /** MiniMessage; may be empty. */
    private String description = "";
    private boolean enabled;

    private int sizeX;
    private int sizeY;
    private int sizeZ;

    /** Where players appear; null until set. */
    private Offset spawn;
    /** Paths by id, in the order they were made. */
    private final Map<String, MapPath> paths = new LinkedHashMap<>();
    /** Tower placement spots: the block a tower's structure starts at. */
    private final List<Offset> placements = new ArrayList<>();

    /** The time of day players see; the world itself stays at night. */
    private int visibleTime;
    private int lives;
    private int startingMoney;
    private int maxPlayers;
    /** A wave set id from {@code waves.yml}. */
    private String waveSet;

    /** Bumped on every save, so a game can tell it started on an older version. */
    private int revision;

    public TDMap(String id, File folder, int lives, int startingMoney, int maxPlayers, String waveSet, int visibleTime) {
        this.id = id;
        this.folder = folder;
        this.name = id;
        this.lives = lives;
        this.startingMoney = startingMoney;
        this.maxPlayers = maxPlayers;
        this.waveSet = waveSet;
        this.visibleTime = visibleTime;
    }

    public File mapFile() {
        return new File(folder, MAP_FILE);
    }

    public boolean hasMap() {
        return sizeX > 0 && sizeY > 0 && sizeZ > 0 && mapFile().isFile();
    }

    /** What still has to be set before the map can be played; empty when it is ready. */
    public List<String> missing() {
        List<String> out = new ArrayList<>();
        if (!hasMap()) {
            out.add("map bounds (save the edit session with bounds set)");
        }
        if (spawn == null) {
            out.add("player spawn");
        }
        boolean complete = false;
        for (MapPath path : paths.values()) {
            complete = complete || path.isComplete();
        }
        if (!complete) {
            out.add("a path with an entrance and an exit");
        }
        if (placements.isEmpty()) {
            out.add("placement blocks");
        }
        return out;
    }

    public boolean isPlayable() {
        return enabled && missing().isEmpty();
    }

    /** The paths enemies can walk. */
    public List<MapPath> completePaths() {
        List<MapPath> out = new ArrayList<>();
        for (MapPath path : paths.values()) {
            if (path.isComplete()) {
                out.add(path);
            }
        }
        return out;
    }

    /** A deep copy, so a game keeps the map as it was when the game started. */
    public TDMap snapshot() {
        TDMap copy = new TDMap(id, folder, lives, startingMoney, maxPlayers, waveSet, visibleTime);
        copy.name = name;
        copy.description = description;
        copy.enabled = enabled;
        copy.sizeX = sizeX;
        copy.sizeY = sizeY;
        copy.sizeZ = sizeZ;
        copy.spawn = spawn;
        for (MapPath path : paths.values()) {
            copy.paths.put(path.getId(), path.copy());
        }
        copy.placements.addAll(placements);
        copy.revision = revision;
        return copy;
    }

    // ---- storage ------------------------------------------------------------------------

    public void save() throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("Could not create " + folder);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("name", name);
        yaml.set("description", description);
        yaml.set("enabled", enabled);
        yaml.set("revision", revision);
        yaml.set("size.x", sizeX);
        yaml.set("size.y", sizeY);
        yaml.set("size.z", sizeZ);
        yaml.set("spawn", spawn == null ? "" : spawn.write());
        yaml.set("settings.time", visibleTime);
        yaml.set("settings.lives", lives);
        yaml.set("settings.starting-money", startingMoney);
        yaml.set("settings.max-players", maxPlayers);
        yaml.set("settings.waves", waveSet);
        yaml.createSection("paths");
        for (MapPath path : paths.values()) {
            String key = "paths." + path.getId();
            yaml.set(key + ".entrances", write(path.getEntrances()));
            yaml.set(key + ".points", write(path.getPoints()));
            yaml.set(key + ".exits", write(path.getExits()));
        }
        yaml.set("placements", write(placements));
        yaml.save(new File(folder, CONFIG_FILE));
    }

    /** Reads {@code folder/config.yml}; settings it lacks take the given defaults. */
    public static TDMap load(String id, File folder, int lives, int money, int maxPlayers, String waveSet, int time) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new File(folder, CONFIG_FILE));
        TDMap map = new TDMap(id, folder,
                yaml.getInt("settings.lives", lives),
                yaml.getInt("settings.starting-money", money),
                yaml.getInt("settings.max-players", maxPlayers),
                yaml.getString("settings.waves", waveSet),
                yaml.getInt("settings.time", time));
        map.name = yaml.getString("name", id);
        map.description = yaml.getString("description", "");
        map.enabled = yaml.getBoolean("enabled", false);
        map.revision = yaml.getInt("revision", 0);
        map.sizeX = yaml.getInt("size.x", 0);
        map.sizeY = yaml.getInt("size.y", 0);
        map.sizeZ = yaml.getInt("size.z", 0);
        map.spawn = Offset.read(yaml.getString("spawn"));
        ConfigurationSection paths = yaml.getConfigurationSection("paths");
        if (paths != null) {
            for (String pathId : paths.getKeys(false)) {
                MapPath path = new MapPath(pathId);
                path.getEntrances().addAll(read(paths.getStringList(pathId + ".entrances")));
                path.getPoints().addAll(read(paths.getStringList(pathId + ".points")));
                path.getExits().addAll(read(paths.getStringList(pathId + ".exits")));
                map.paths.put(pathId, path);
            }
        }
        map.placements.addAll(read(yaml.getStringList("placements")));
        return map;
    }

    private static List<String> write(List<Offset> offsets) {
        List<String> out = new ArrayList<>(offsets.size());
        for (Offset offset : offsets) {
            out.add(offset.write());
        }
        return out;
    }

    private static List<Offset> read(List<String> lines) {
        List<Offset> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            Offset offset = Offset.read(line);
            if (offset != null) {
                out.add(offset);
            }
        }
        return out;
    }
}
