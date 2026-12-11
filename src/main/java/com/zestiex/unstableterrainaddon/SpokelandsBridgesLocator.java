package com.zestiex.unstableterrainaddon;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/** Identifies chunks inside Unstable Terrain's Spokelands Bridges region without coupling to its internals. */
public final class SpokelandsBridgesLocator {
    public static final ResourceKey<NoiseGeneratorSettings> UNSTABLE_SETTINGS =
            ResourceKey.create(Registries.NOISE_SETTINGS, Identifier.fromNamespaceAndPath("greatsea", "unstable"));

    private SpokelandsBridgesLocator() {}

    public static boolean isUnstableOverworld(ServerLevel world) {
        return world.dimension().equals(Level.OVERWORLD)
                && world.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator
                && generator.stable(UNSTABLE_SETTINGS);
    }

    public static boolean isNegativeFace(int x, int z) {
        return Math.abs((long) x) >= Math.abs((long) z) ? x < 0 : z < 0;
    }

    public static long depth(AddonConfig.RegionBounds bounds, int x, int z) {
        return Math.max(0L, Math.max(Math.abs((long) x), Math.abs((long) z)) - bounds.entryBoundary());
    }

    public static boolean isBridgesRegion(AddonConfig.RegionBounds bounds, int x, int z) {
        long maxAbs = Math.max(Math.abs((long) x), Math.abs((long) z));
        if (maxAbs < bounds.entryBoundary() || !isNegativeFace(x, z)) return false;
        long d = maxAbs - bounds.entryBoundary();
        return d >= bounds.bridgesStart() && d < bounds.bridgesEnd();
    }

    public static boolean isBridgesChunk(ServerLevel world, LevelChunk chunk, AddonConfig.RegionBounds bounds) {
        if (!isUnstableOverworld(world)) return false;
        int cx = chunk.getPos().getMinBlockX() + 8;
        int cz = chunk.getPos().getMinBlockZ() + 8;
        return isBridgesRegion(bounds, cx, cz) && chunk.getNoiseBiome(2, 0, 2).is(Biomes.DRIPSTONE_CAVES);
    }

    public static long mix(long seed, long a, long b) {
        long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xBF58476D1CE4E5B9L);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    public static double unit(long hash) {
        return ((hash >>> 11) * 0x1.0p-53);
    }
}
