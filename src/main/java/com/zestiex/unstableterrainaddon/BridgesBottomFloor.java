package com.zestiex.unstableterrainaddon;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Generates a continuous, bedrock-backed cavern bottom floor across Spokelands Bridges
 * so floating dripstone towers are grounded and open void underneath is eliminated.
 */
public final class BridgesBottomFloor {
    private BridgesBottomFloor() {}

    public static int floorY(long worldSeed, int worldX, int worldZ, AddonConfig config) {
        double n1 = valueNoise(worldSeed ^ 0x42524944474546L, worldX / 56.0, worldZ / 56.0);
        double n2 = valueNoise(worldSeed ^ 0x464C4F4F5232L, worldX / 18.0, worldZ / 18.0);
        double combined = Math.max(-1.0, Math.min(1.0, (n1 * 0.74) + (n2 * 0.26)));
        int y = config.bottomFloorBaseY + (int) Math.round(combined * config.bottomFloorVariation);
        return Math.max(-60, Math.min(config.maxBottomFloorY, y));
    }

    public static int[][] targetHeights(long worldSeed, int minBlockX, int minBlockZ, AddonConfig config) {
        int[][] heights = new int[16][16];
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                heights[lx][lz] = floorY(worldSeed, minBlockX + lx, minBlockZ + lz, config);
            }
        }
        return heights;
    }

    public static int[][] fillVoidBottom(ChunkView chunk, long worldSeed, AddonConfig config) {
        int minX = chunk.minBlockX();
        int minZ = chunk.minBlockZ();
        int minY = chunk.minY();
        int maxY = chunk.maxY();
        int[][] heights = targetHeights(worldSeed, minX, minZ, config);
        boolean modified = false;

        for (int lz = 0; lz < 16; lz++) {
            int wz = minZ + lz;
            for (int lx = 0; lx < 16; lx++) {
                int wx = minX + lx;
                int targetY = Math.min(maxY - 4, Math.max(minY + 4, heights[lx][lz]));
                heights[lx][lz] = targetY;

                // Ensure solid bedrock seal at chunk bottom
                if (!chunk.getBlock(lx, minY, lz).is(Blocks.BEDROCK)) {
                    chunk.setBlock(lx, minY, lz, Blocks.BEDROCK.defaultBlockState());
                    modified = true;
                }

                BlockState topState = null;
                for (int y = minY + 1; y <= targetY; y++) {
                    if (!chunk.getBlock(lx, y, lz).isAir()) continue;
                    BlockState fill = blockFor(worldSeed, wx, y, wz, minY, targetY);
                    chunk.setBlock(lx, y, lz, fill);
                    if (y == targetY) topState = fill;
                    modified = true;
                }
                if (topState != null) {
                    chunk.updateHeightmap(lx, targetY, lz, topState);
                }
            }
        }

        if (modified) chunk.markModified();
        return heights;
    }

    private static BlockState blockFor(long seed, int wx, int y, int wz, int minY, int targetY) {
        if (y <= minY + 3) {
            long h = SpokelandsBridgesLocator.mix(seed ^ 0x424544524F434BL, wx * 31L + y, wz);
            double bedrockChance = 1.0 - (y - minY) * 0.25;
            return SpokelandsBridgesLocator.unit(h) < bedrockChance
                    ? Blocks.BEDROCK.defaultBlockState()
                    : Blocks.DEEPSLATE.defaultBlockState();
        }
        if (y == targetY) {
            double patch = valueNoise(seed ^ 0x4D4F53535041L, wx / 14.0, wz / 14.0);
            if (patch > 0.34) return Blocks.MOSS_BLOCK.defaultBlockState();
            double spec = SpokelandsBridgesLocator.unit(
                    SpokelandsBridgesLocator.mix(seed ^ 0x544F50464C4F4FL, wx, wz));
            if (spec < 0.32) return Blocks.DRIPSTONE_BLOCK.defaultBlockState();
            if (spec < 0.46) return Blocks.ANDESITE.defaultBlockState();
            return Blocks.STONE.defaultBlockState();
        }
        if (y >= targetY - 3) {
            long h = SpokelandsBridgesLocator.mix(seed ^ 0x535542464C4F4FL, wx * 17L + y, wz);
            double r = SpokelandsBridgesLocator.unit(h);
            if (r < 0.24) return Blocks.DRIPSTONE_BLOCK.defaultBlockState();
            if (r < 0.38) return Blocks.ANDESITE.defaultBlockState();
            return Blocks.STONE.defaultBlockState();
        }
        if (y < -48) {
            return ((wx + y + wz) & 7) == 0 ? Blocks.STONE.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState();
        }
        return ((wx + y + wz) & 9) == 0 ? Blocks.ANDESITE.defaultBlockState() : Blocks.STONE.defaultBlockState();
    }

    private static double valueNoise(long seed, double x, double z) {
        int ix = (int) Math.floor(x);
        int iz = (int) Math.floor(z);
        double fx = x - ix;
        double fz = z - iz;
        double ux = fx * fx * (3.0 - 2.0 * fx);
        double uz = fz * fz * (3.0 - 2.0 * fz);

        double n00 = signedUnit(seed, ix, iz);
        double n10 = signedUnit(seed, ix + 1, iz);
        double n01 = signedUnit(seed, ix, iz + 1);
        double n11 = signedUnit(seed, ix + 1, iz + 1);

        double low = n00 + (n10 - n00) * ux;
        double high = n01 + (n11 - n01) * ux;
        return low + (high - low) * uz;
    }

    private static double signedUnit(long seed, int x, int z) {
        return SpokelandsBridgesLocator.unit(SpokelandsBridgesLocator.mix(seed, x, z)) * 2.0 - 1.0;
    }
}
