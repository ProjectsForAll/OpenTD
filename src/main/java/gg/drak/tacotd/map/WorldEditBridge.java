package gg.drak.tacotd.map;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import org.bukkit.Bukkit;
import org.bukkit.World;

/**
 * Finds the WorldEdit API and turns Bukkit worlds into WorldEdit worlds, wherever WorldEdit
 * comes from:
 * <ul>
 *   <li>the WorldEdit or FastAsyncWorldEdit plugin, through {@code BukkitAdapter};</li>
 *   <li>the WorldEdit NeoForge mod on a NeoForge + Paper hybrid (NeoFastPaper, Youer), through
 *       {@code NeoForgeAdapter} and the world's {@code ServerLevel}. The mod has no Bukkit side,
 *       so {@code BukkitAdapter} does not exist there.</li>
 * </ul>
 * The mod is reached by reflection only, since TacoTD does not compile against NeoForge.
 */
public final class WorldEditBridge {
    private static final String WORLDEDIT_CLASS = "com.sk89q.worldedit.WorldEdit";
    private static final String BUKKIT_ADAPTER_CLASS = "com.sk89q.worldedit.bukkit.BukkitAdapter";
    private static final String NEOFORGE_ADAPTER_CLASS = "com.sk89q.worldedit.neoforge.NeoForgeAdapter";
    private static final String MOD_LIST_CLASS = "net.neoforged.fml.ModList";
    private static final String MOD_ID = "worldedit";

    /** Turns a {@code ServerLevel} into a WorldEdit world; found once, on first use. */
    private static volatile LevelAdapter levelAdapter;

    private WorldEditBridge() {
    }

    /** Where the WorldEdit API comes from, or {@code null} when it is not installed. */
    public static String source() {
        if (Bukkit.getPluginManager().isPluginEnabled("FastAsyncWorldEdit") && present(BUKKIT_ADAPTER_CLASS)) {
            return "the FastAsyncWorldEdit plugin";
        }
        if (Bukkit.getPluginManager().isPluginEnabled("WorldEdit") && present(BUKKIT_ADAPTER_CLASS)) {
            return "the WorldEdit plugin";
        }
        if (modLoaded() && present(WORLDEDIT_CLASS) && present(NEOFORGE_ADAPTER_CLASS)) {
            return "the WorldEdit mod";
        }
        return null;
    }

    /** Whether the WorldEdit API can be used. */
    public static boolean available() {
        return source() != null;
    }

    /** The WorldEdit world for {@code world}. */
    public static com.sk89q.worldedit.world.World adapt(World world) {
        if (present(BUKKIT_ADAPTER_CLASS)) {
            return Plugin.adapt(world);
        }
        return modAdapter().adapt(handle(world));
    }

    private static boolean present(String name) {
        try {
            Class.forName(name, false, WorldEditBridge.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError exception) {
            return false;
        }
    }

    /** Whether NeoForge reports the WorldEdit mod as loaded; false on a server without NeoForge. */
    private static boolean modLoaded() {
        try {
            Class<?> modList = Class.forName(MOD_LIST_CLASS, false, WorldEditBridge.class.getClassLoader());
            Object list = modList.getMethod("get").invoke(null);
            return list != null && (Boolean) modList.getMethod("isLoaded", String.class).invoke(list, MOD_ID);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            return false;
        }
    }

    /** The {@code ServerLevel} behind a CraftBukkit world. */
    private static Object handle(World world) {
        try {
            return world.getClass().getMethod("getHandle").invoke(world);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not reach the server level of " + world.getName(), exception);
        }
    }

    private static LevelAdapter modAdapter() {
        LevelAdapter adapter = levelAdapter;
        if (adapter == null) {
            adapter = findModAdapter();
            levelAdapter = adapter;
        }
        return adapter;
    }

    /**
     * WorldEdit 7.4 has {@code NeoForgeAdapter.get().fromNativeWorld(Level)}; earlier versions
     * have a static {@code NeoForgeAdapter.adapt(ServerLevel)}. Either is accepted.
     */
    private static LevelAdapter findModAdapter() {
        Class<?> adapterClass;
        try {
            adapterClass = Class.forName(NEOFORGE_ADAPTER_CLASS, true, WorldEditBridge.class.getClassLoader());
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("WorldEdit has neither a Bukkit nor a NeoForge adapter", exception);
        }
        for (Method method : adapterClass.getMethods()) {
            if (method.getName().equals("fromNativeWorld") && method.getParameterCount() == 1
                    && !Modifier.isStatic(method.getModifiers())) {
                try {
                    Object instance = adapterClass.getMethod("get").invoke(null);
                    return level -> (com.sk89q.worldedit.world.World) method.invoke(instance, level);
                } catch (ReflectiveOperationException exception) {
                    throw new IllegalStateException("Could not get the WorldEdit NeoForge adapter", exception);
                }
            }
        }
        for (Method method : adapterClass.getMethods()) {
            if (method.getName().equals("adapt") && method.getParameterCount() == 1
                    && Modifier.isStatic(method.getModifiers())
                    && com.sk89q.worldedit.world.World.class.isAssignableFrom(method.getReturnType())
                    && method.getParameterTypes()[0].getName().endsWith("ServerLevel")) {
                return level -> (com.sk89q.worldedit.world.World) method.invoke(null, level);
            }
        }
        throw new IllegalStateException("This WorldEdit NeoForge version has no way to adapt a server level");
    }

    @FunctionalInterface
    private interface LevelAdapter {
        com.sk89q.worldedit.world.World adapt0(Object level) throws ReflectiveOperationException;

        default com.sk89q.worldedit.world.World adapt(Object level) {
            try {
                return adapt0(level);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Could not adapt a server level for WorldEdit", exception);
            }
        }
    }

    /** Kept apart so {@code BukkitAdapter} is only linked when it exists. */
    private static final class Plugin {
        private Plugin() {
        }

        static com.sk89q.worldedit.world.World adapt(World world) {
            return com.sk89q.worldedit.bukkit.BukkitAdapter.adapt(world);
        }
    }
}
