package gg.drak.tacotd.map;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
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
import gg.drak.tacotd.util.Cuboid;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.bukkit.World;

/**
 * Maps as FastAsyncWorldEdit schematics: saving an edited region, pasting a map into an
 * instance and clearing an instance afterwards. Every operation runs on this class's own worker
 * thread, which FAWE allows, and completes its future there; callers hop back to the main thread.
 *
 * <p>Maps are saved with their air and with the region's lowest corner as the clipboard origin.
 * A map is pasted with its lowest corner at the given point and its air skipped, so pasting only
 * touches the map's own blocks; the slot it lands in must already be empty.
 *
 * <p>This class is only created once FastAsyncWorldEdit (or WorldEdit) is known to be enabled
 * ({@link gg.drak.tacotd.TacoTD#worldEditPresent()}), since it refers to their API.
 */
public final class Schematics {
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "TacoTD-Schematics");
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

    private EditSession session(World world) {
        return WorldEdit.getInstance().newEditSessionBuilder()
                .world(BukkitAdapter.adapt(world))
                .fastMode(true)
                .limitUnlimited()
                .changeSetNull()
                .build();
    }

    private static BlockVector3 min(Cuboid box) {
        return BlockVector3.at(box.minX(), box.minY(), box.minZ());
    }

    private static BlockVector3 max(Cuboid box) {
        return BlockVector3.at(box.maxX(), box.maxY(), box.maxZ());
    }

    /**
     * Writes the blocks of {@code region} in {@code world}, air included, to {@code file} as a
     * Sponge v3 schematic whose origin is the region's lowest corner. Completes with the number
     * of blocks in the region. Entities are not saved: paths and placement spots are kept in the map's config.
     */
    public CompletableFuture<Long> save(World world, Cuboid region, File file) {
        return CompletableFuture.supplyAsync(() -> {
            CuboidRegion area = new CuboidRegion(BukkitAdapter.adapt(world), min(region), max(region));
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                throw new IllegalStateException("Could not create " + parent);
            }
            File temporary = new File(file.getPath() + ".tmp");
            try (BlockArrayClipboard clipboard = new BlockArrayClipboard(area)) {
                clipboard.setOrigin(area.getMinimumPoint());
                try (EditSession session = session(world)) {
                    ForwardExtentCopy copy = new ForwardExtentCopy(session, area, clipboard, area.getMinimumPoint());
                    copy.setCopyingEntities(false);
                    Operations.complete(copy);
                }
                try (ClipboardWriter writer = BuiltInClipboardFormat.SPONGE_V3_SCHEMATIC.getWriter(new FileOutputStream(temporary))) {
                    writer.write(clipboard);
                }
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
            return region.volume();
        }, worker);
    }

    /** The size of a saved map, read from its file. */
    public CompletableFuture<MapSize> size(File file) {
        return CompletableFuture.supplyAsync(() -> {
            try (Clipboard clipboard = read(file)) {
                BlockVector3 dimensions = clipboard.getDimensions();
                return new MapSize(dimensions.x(), dimensions.y(), dimensions.z());
            }
        }, worker);
    }

    /**
     * Pastes the map in {@code file} with its lowest corner at {@code x}/{@code y}/{@code z}.
     * With {@code ignoreAir} the map's air is skipped. Completes with the map's size.
     */
    public CompletableFuture<MapSize> paste(File file, World world, int x, int y, int z, boolean ignoreAir) {
        return CompletableFuture.supplyAsync(() -> {
            try (Clipboard clipboard = read(file)) {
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
                }
                BlockVector3 dimensions = clipboard.getDimensions();
                return new MapSize(dimensions.x(), dimensions.y(), dimensions.z());
            }
        }, worker);
    }

    /** Sets every block of {@code region} to air. */
    public CompletableFuture<Void> clear(World world, Cuboid region) {
        return CompletableFuture.runAsync(() -> {
            try (EditSession session = session(world)) {
                CuboidRegion area = new CuboidRegion(BukkitAdapter.adapt(world), min(region), max(region));
                session.setBlocks((com.sk89q.worldedit.regions.Region) area, BlockTypes.AIR.getDefaultState());
            }
        }, worker);
    }

    private Clipboard read(File file) {
        ClipboardFormat format = ClipboardFormats.findByFile(file);
        if (format == null) {
            throw new IllegalStateException(file.getName() + " is not a schematic FastAsyncWorldEdit can read");
        }
        try (ClipboardReader reader = format.getReader(new FileInputStream(file))) {
            return reader.read();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read " + file.getName(), exception);
        }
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
