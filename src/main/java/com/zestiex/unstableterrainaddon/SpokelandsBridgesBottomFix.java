package com.zestiex.unstableterrainaddon;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Applies the Spokelands Bridges bottom cavern floor, stalagmites, and stone-based Plains village houses. */
public final class SpokelandsBridgesBottomFix {
    public record Result(boolean floorFilled, boolean housePlaced, int stalagmiteColumns) {}

    private SpokelandsBridgesBottomFix() {}

    public static void onChunkLoad(ServerLevel world, LevelChunk chunk, AddonConfig config, AddonConfig.RegionBounds bounds) {
        if (!config.enabled) return;
        if (!SpokelandsBridgesLocator.isBridgesChunk(world, chunk, bounds)) return;
        apply(ChunkView.of(chunk), world.getSeed(), config);
    }

    public static Result apply(ChunkView chunk, long worldSeed, AddonConfig config) {
        if (!config.enabled) return new Result(false, false, 0);
        int[][] targetFloorY = config.bottomFloorEnabled
                ? BridgesBottomFloor.fillVoidBottom(chunk, worldSeed, config)
                : BridgesBottomFloor.targetHeights(worldSeed, chunk.minBlockX(), chunk.minBlockZ(), config);
        CavernFloorScanner scan = CavernFloorScanner.scanAtFloor(chunk, targetFloorY);
        boolean[][] occupied = PlainsVillageHouseBuilder.tryPlace(chunk, worldSeed, scan, config);
        boolean housePlaced = anyTrue(occupied);
        int stalagmites = BridgesStalagmites.populate(chunk, worldSeed, scan, occupied, config);
        chunk.finish();
        return new Result(config.bottomFloorEnabled, housePlaced, stalagmites);
    }

    private static boolean anyTrue(boolean[][] mask) {
        for (boolean[] row : mask) {
            for (boolean cell : row) {
                if (cell) return true;
            }
        }
        return false;
    }
}
