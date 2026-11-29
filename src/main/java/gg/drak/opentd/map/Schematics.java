package gg.drak.opentd.map;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.BuiltInClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardWriter;
import com.sk89q.worldedit.function.operation.ForwardExtentCopy;
import com.sk89q.worldedit.function.operation.Operation;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.block.BlockTypes;
import gg.drak.opentd.util.Cuboid;
import gg.drak.opentd.util.Tasks;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.bukkit.World;

/**
 * Maps as WorldEdit schematics: saving an edited region, pasting a map into an instance and
 * clearing an instance afterwards. Only the WorldEdit API is used, so the WorldEdit or
 * FastAsyncWorldEdit plugin, or the WorldEdit mod on a NeoForge hybrid, can be installed.
 * {@link WorldEditBridge} turns Bukkit worlds into WorldEdit worlds for each of them.
 *
 * <p>WorldEdit only changes or reads a world safely on the main thread, so every world operation
 * runs there. Reading and writing schematic files runs on this class's own worker thread. Every
 * future completes on either thread, and callers hop back to the main thread themselves.
 * Clearing is spread over several ticks ({@link #CLEAR_COLUMNS_PER_TICK} chunk columns each), so
 * ending a game never freezes the server.
 *
 * <p>Maps are saved with their air and with the region's lowest corner as the clipboard origin.
 * A map is pasted with its lowest corner at the given point and its air skipped, so pasting only
 * touches the map's own blocks; the slot it lands in must already be empty.
 *
 * <p>This class is only created once the WorldEdit API is known to be there
 * ({@link WorldEditBridge#available()}), since it refers to it.
 */
public final class Schematics {
    /** 16 x 16 block columns, at full height, cleared per tick. */
    private static final int CLEAR_COLUMNS_PER_TICK = 4;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "OpenTD-Schematics");
        thread.setDaemon(true);
        return thread;
    });

    public Schematics() {
    }

    public void shutdown() {
        worker.shutdown();
        try {
            if (!worker.awaitTermination(10, TimeUnit.SECONDS)) {
                worker.shutdownNow();
            }
        } catch (InterruptedException exception) {
            worker.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static EditSession session(World world) {
        return WorldEdit.getInstance().newEditSessionBuilder()
                .world(WorldEditBridge.adapt(world))
                .maxBlocks(-1)
                .build();
    }

    private static BlockVector3 min(Cuboid box) {
        return BlockVector3.at(box.minX(), box.minY(), box.minZ());
    }

    private static BlockVector3 max(Cuboid box) {
        return BlockVector3.at(box.maxX(), box.maxY(), box.maxZ());
    }

    /** Runs {@code task} on the main thread, completing with its result or failure. */
    private static <T> CompletableFuture<T> onMain(java.util.function.Supplier<T> task) {
        CompletableFuture<T> future = new CompletableFuture<>();
        Tasks.ensureSync(() -> {
            try {
                future.complete(task.get());
            } catch (Throwable throwable) {
                future.completeExceptionally(throwable);
            }
        });
        return future;
    }

    /**
     * Writes the blocks of {@code region} in {@code world}, air included, to {@code file} as a
     * Sponge v3 schematic whose origin is the region's lowest corner. The blocks are copied on
     * the main thread and written to the file on the worker. Completes with the number of blocks
     * in the region. Entities are not saved: paths and placement spots are kept in the map's
     * config.
     */
    public CompletableFuture<Long> save(World world, Cuboid region, File file) {
        return onMain(() -> {
            CuboidRegion area = new CuboidRegion(WorldEditBridge.adapt(world), min(region), max(region));
            BlockArrayClipboard clipboard = new BlockArrayClipboard(area);
            clipboard.setOrigin(area.getMinimumPoint());
            try (EditSession session = session(world)) {
                ForwardExtentCopy copy = new ForwardExtentCopy(session, area, clipboard, area.getMinimumPoint());
                copy.setCopyingEntities(false);
                Operations.complete(copy);
            } catch (com.sk89q.worldedit.WorldEditException exception) {
                throw new IllegalStateException("Could not copy the map region", exception);
            }
            return clipboard;
        }).thenApplyAsync(clipboard -> {
            write(clipboard, file);
            return region.volume();
        }, worker);
    }

    private static void write(Clipboard clipboard, File file) {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IllegalStateException("Could not create " + parent);
        }
        File temporary = new File(file.getPath() + ".tmp");
        try (ClipboardWriter writer = BuiltInClipboardFormat.SPONGE_V3_SCHEMATIC.getWriter(new FileOutputStream(temporary))) {
            writer.write(clipboard);
        } catch (IOException | RuntimeException exception) {
            temporary.delete();
            throw new IllegalStateException("Could not save " + file.getName(), exception);
        }
        // Written aside first, so a failed save never leaves a half-written map behind.
        if (file.exists() && !file.delete()) {
            temporary.delete();
            throw new IllegalStateException("Could not replace " + file);
        }
        if (!temporary.renameTo(file)) {
            throw new IllegalStateException("Could not move " + temporary + " to " + file);
        }
    }

    /** The size of a saved map, read from its file. */
    public CompletableFuture<MapSize> size(File file) {
        return CompletableFuture.supplyAsync(() -> sizeOf(read(file)), worker);
    }

    /**
     * Pastes the map in {@code file} with its lowest corner at {@code x}/{@code y}/{@code z}:
     * read on the worker, pasted on the main thread. With {@code ignoreAir} the map's air is
     * skipped. Completes with the map's size.
     */
    public CompletableFuture<MapSize> paste(File file, World world, int x, int y, int z, boolean ignoreAir) {
        return CompletableFuture.supplyAsync(() -> read(file), worker)
                .thenCompose(clipboard -> onMain(() -> {
                    // The paste point is where the clipboard's origin lands; offset it so the lowest
                    // corner lands on x/y/z whatever origin the file was written with.
                    BlockVector3 offset = clipboard.getOrigin().subtract(clipboard.getMinimumPoint());
                    BlockVector3 to = BlockVector3.at(x, y, z).add(offset);
                    try (EditSession session = session(world)) {
                        Operation operation = new ClipboardHolder(clipboard)
                                .createPaste(session)
                                .to(to)
                                .ignoreAirBlocks(ignoreAir)
                                .copyEntities(false)
                                .build();
                        Operations.complete(operation);
                    } catch (com.sk89q.worldedit.WorldEditException exception) {
                        throw new IllegalStateException("Could not paste " + file.getName(), exception);
                    }
                    return sizeOf(clipboard);
                }));
    }

    /** Sets every block of {@code region} to air, a few chunk columns per tick on the main thread. */
    public CompletableFuture<Void> clear(World world, Cuboid region) {
        List<Cuboid> columns = new ArrayList<>();
        for (int cx = region.minX() >> 4; cx <= region.maxX() >> 4; cx++) {
            for (int cz = region.minZ() >> 4; cz <= region.maxZ() >> 4; cz++) {
                columns.add(new Cuboid(region.world(),
                        Math.max(region.minX(), cx << 4), region.minY(), Math.max(region.minZ(), cz << 4),
                        Math.min(region.maxX(), (cx << 4) + 15), region.maxY(), Math.min(region.maxZ(), (cz << 4) + 15)));
            }
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        Tasks.ensureSync(() -> clearStep(world, columns, 0, future));
        return future;
    }

    private void clearStep(World world, List<Cuboid> columns, int from, CompletableFuture<Void> future) {
        int to = Math.min(columns.size(), from + CLEAR_COLUMNS_PER_TICK);
        try (EditSession session = session(world)) {
            for (int i = from; i < to; i++) {
                Cuboid column = columns.get(i);
                CuboidRegion area = new CuboidRegion(WorldEditBridge.adapt(world), min(column), max(column));
                session.setBlocks((com.sk89q.worldedit.regions.Region) area, BlockTypes.AIR.getDefaultState());
            }
        } catch (Throwable throwable) {
            future.completeExceptionally(throwable);
            return;
        }
        if (to >= columns.size()) {
            future.complete(null);
        } else {
            Tasks.later(() -> clearStep(world, columns, to, future), 1L);
        }
    }

    private static Clipboard read(File file) {
        ClipboardFormat format = ClipboardFormats.findByPath(file.toPath());
        if (format == null) {
            throw new IllegalStateException(file.getName() + " is not a schematic WorldEdit can read");
        }
        try (ClipboardReader reader = format.getReader(new FileInputStream(file))) {
            return reader.read();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read " + file.getName(), exception);
        }
    }

    private static MapSize sizeOf(Clipboard clipboard) {
        BlockVector3 dimensions = clipboard.getDimensions();
        return new MapSize(dimensions.x(), dimensions.y(), dimensions.z());
    }

    /** A map's size in blocks. */
    @lombok.Value
    @lombok.experimental.Accessors(fluent = true)
    public static final class MapSize {
        private final int x;
        private final int y;
        private final int z;
    }
}
