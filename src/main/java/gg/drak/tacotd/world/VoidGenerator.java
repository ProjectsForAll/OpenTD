package gg.drak.tacotd.world;

import java.util.Random;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.generator.ChunkGenerator;

/**
 * Generates empty worlds: every chunk is air, with no structures, caves or mobs.
 *
 * <p>The TacoTD world uses it, and so can any other world: TacoTD is also a world
 * generator plugin, so {@code generator: TacoTD} in {@code bukkit.yml} (or a world
 * manager's generator option) makes an empty world with it.
 */
public final class VoidGenerator extends ChunkGenerator {
    @Override
    public boolean shouldGenerateNoise() {
        return false;
    }

    @Override
    public boolean shouldGenerateSurface() {
        return false;
    }

    @Override
    public boolean shouldGenerateCaves() {
        return false;
    }

    @Override
    public boolean shouldGenerateDecorations() {
        return false;
    }

    @Override
    public boolean shouldGenerateMobs() {
        return false;
    }

    @Override
    public boolean shouldGenerateStructures() {
        return false;
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, 0.5, 100, 0.5);
    }
}
