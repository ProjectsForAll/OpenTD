package gg.drak.tacotd.map;

import gg.drak.tacotd.TacoTD;
import gg.drak.tacotd.config.MainConfig;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Every map, one folder each under {@code plugins/TacoTD/maps/}. A folder is a map when it holds
 * a {@code config.yml}; the folder name is the map's id.
 *
 * <p>The maps bundled in the jar are written there only when the {@code maps/} folder does not
 * exist yet, so a bundled map a server deleted stays deleted.
 *
 * <p>Deleting a map moves its folder to {@code maps/.deleted/}, so a map deleted by mistake can
 * be put back by moving the folder again.
 */
public final class MapRegistry {
    private static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,32}");
    /** The maps shipped in the jar, each as {@code maps/<id>/config.yml} and {@code map.schem}. */
    private static final String[] DEFAULTS = {"taco"};

    private final TacoTD plugin;
    private final Map<String, TDMap> maps = new TreeMap<>();

    public MapRegistry(TacoTD plugin) {
        this.plugin = plugin;
    }

    public File root() {
        return new File(plugin.getDataFolder(), "maps");
    }

    public static boolean validId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    /**
     * Reads every map folder again. Games keep the map they started with. A map open in an edit
     * session keeps its object, so the session's next save is not lost or written over newer
     * changes.
     */
    public void load() {
        Map<String, TDMap> edited = new TreeMap<>();
        if (plugin.getEditor() != null) {
            for (TDMap map : maps.values()) {
                if (plugin.getEditor().sessionFor(map) != null) {
                    edited.put(map.getId(), map);
                }
            }
        }
        if (!root().isDirectory()) {
            for (String id : DEFAULTS) {
                plugin.saveResource("maps/" + id + "/" + TDMap.CONFIG_FILE, false);
                plugin.saveResource("maps/" + id + "/" + TDMap.MAP_FILE, false);
            }
        }
        maps.clear();
        File[] folders = root().listFiles(File::isDirectory);
        if (folders != null) {
            MainConfig config = plugin.getMainConfig();
            for (File folder : folders) {
                String id = folder.getName().toLowerCase(Locale.ROOT);
                if (!validId(id) || !new File(folder, TDMap.CONFIG_FILE).isFile()) {
                    continue;
                }
                try {
                    maps.put(id, TDMap.load(id, folder, config.defaultLives(), config.defaultMoney(),
                            config.defaultMaxPlayers(), config.defaultWaveSet(), config.defaultVisibleTime()));
                } catch (RuntimeException exception) {
                    plugin.logSevere("Could not load map " + id, exception);
                }
            }
        }
        maps.putAll(edited);
    }

    public TDMap get(String id) {
        return id == null ? null : maps.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<TDMap> all() {
        return Collections.unmodifiableCollection(maps.values());
    }

    public List<String> ids() {
        return new ArrayList<>(maps.keySet());
    }

    /** Ids of the maps players can play right now. */
    public List<String> playableIds() {
        List<String> out = new ArrayList<>();
        for (TDMap map : maps.values()) {
            if (map.isPlayable()) {
                out.add(map.getId());
            }
        }
        return out;
    }

    /** Creates and saves an empty, disabled map. The id must be valid and unused. */
    public TDMap create(String id) throws IOException {
        String key = id.toLowerCase(Locale.ROOT);
        if (!validId(key) || maps.containsKey(key)) {
            throw new IllegalArgumentException(id);
        }
        MainConfig config = plugin.getMainConfig();
        TDMap map = new TDMap(key, new File(root(), key), config.defaultLives(), config.defaultMoney(),
                config.defaultMaxPlayers(), config.defaultWaveSet(), config.defaultVisibleTime());
        map.save();
        maps.put(key, map);
        return map;
    }

    /** Moves the map's folder to {@code maps/.deleted/<id>-<time>} and forgets it. */
    public void delete(TDMap map) throws IOException {
        File trash = new File(root(), ".deleted");
        if (!trash.isDirectory() && !trash.mkdirs()) {
            throw new IOException("Could not create " + trash);
        }
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
        File target = new File(trash, map.getId() + "-" + stamp);
        if (map.getFolder().exists() && !map.getFolder().renameTo(target)) {
            throw new IOException("Could not move " + map.getFolder() + " to " + target);
        }
        maps.remove(map.getId());
    }
}
