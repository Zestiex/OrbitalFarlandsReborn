package com.zestiex.unstableterrainaddon;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Scans each column in a chunk to locate the true bottom cavern floor and overhead air clearance. */
public final class CavernFloorScanner {
    public static final int NO_FLOOR = Integer.MIN_VALUE;

    public final int[][] floorY = new int[16][16];
    public final int[][] headroom = new int[16][16];
    public final boolean[][] hasFloorStructure = new boolean[16][16];

    private CavernFloorScanner() {}

    /**
     * Evaluates only the exact target bottom cavern floor height per column so high mossy ledges on
     * floating dripstone towers are never mistaken for the cavern bottom floor.
     */
    public static CavernFloorScanner scanAtFloor(ChunkView chunk, int[][] targetFloorY) {
        CavernFloorScanner result = new CavernFloorScanner();
        int minY = chunk.minY();
        int maxY = chunk.maxY();

        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int y = targetFloorY[lx][lz];
                if (y <= minY + 1 || y >= maxY - 1) {
                    result.floorY[lx][lz] = NO_FLOOR;
                    result.headroom[lx][lz] = 0;
                    continue;
                }
                BlockState at = chunk.getBlock(lx, y, lz);
                if (!isNaturalFloorBlock(at) || !chunk.getBlock(lx, y + 1, lz).isAir()) {
                    result.floorY[lx][lz] = NO_FLOOR;
                    result.headroom[lx][lz] = 0;
                    continue;
                }
                result.floorY[lx][lz] = y;
                result.headroom[lx][lz] = measureHeadroom(chunk, y, maxY, lx, lz);
                result.hasFloorStructure[lx][lz] = hasStructureAbove(chunk, y, maxY, lx, lz);
            }
        }
        return result;
    }

    public static CavernFloorScanner scan(ChunkView chunk, int maxBottomFloorY) {
        CavernFloorScanner result = new CavernFloorScanner();
        int minY = chunk.minY();
        int maxY = chunk.maxY();
        int topSearch = Math.min(maxBottomFloorY, maxY - 2);

        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int foundY = NO_FLOOR;
                int fallbackY = NO_FLOOR;
                int foundAir = 0;
                int fallbackAir = 0;
                for (int y = minY + 2; y <= topSearch; y++) {
                    BlockState at = chunk.getBlock(lx, y, lz);
                    if (!isNaturalFloorBlock(at)) continue;
                    if (!chunk.getBlock(lx, y + 1, lz).isAir()) continue;
                    if (!isSolidSupportingRock(chunk.getBlock(lx, y - 1, lz))
                            || !isSolidSupportingRock(chunk.getBlock(lx, y - 2, lz))) {
                        continue;
                    }
                    int air = measureHeadroom(chunk, y, maxY, lx, lz);
                    if (air >= 4) {
                        foundY = y;
                        foundAir = air;
                        break;
                    }
                    if (air >= 3 && fallbackY == NO_FLOOR) {
                        fallbackY = y;
                        fallbackAir = air;
                    }
                }
                if (foundY == NO_FLOOR) {
                    foundY = fallbackY;
                    foundAir = fallbackAir;
                }
                result.floorY[lx][lz] = foundY;
                result.headroom[lx][lz] = foundAir;
                if (foundY == NO_FLOOR) continue;

                result.hasFloorStructure[lx][lz] = hasStructureAbove(chunk, foundY, maxY, lx, lz);
            }
        }
        return result;
    }

    private static int measureHeadroom(ChunkView chunk, int floorY, int maxY, int lx, int lz) {
        int air = 0;
        int limit = Math.min(maxY, floorY + 64);
        int ay = floorY + 1;
        while (ay <= limit) {
            int secY = ay >> 4;
            if (chunk.isSectionEmpty(secY)) {
                int nextSecBottom = (secY + 1) << 4;
                int step = Math.min(nextSecBottom - 1, limit) - ay + 1;
                air += step;
                ay += step;
                continue;
            }
            if (chunk.getBlock(lx, ay, lz).isAir()) {
                air++;
                ay++;
            } else {
                break;
            }
        }
        return air;
    }

    private static boolean hasStructureAbove(ChunkView chunk, int floorY, int maxY, int lx, int lz) {
        int structCeiling = Math.min(maxY, floorY + 8);
        for (int y = floorY; y <= structCeiling; y++) {
            if (isManMadeStructureBlock(chunk.getBlock(lx, y, lz))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isNaturalFloorBlock(BlockState state) {
        return state.is(Blocks.STONE)
                || state.is(Blocks.DEEPSLATE)
                || state.is(Blocks.MOSS_BLOCK)
                || state.is(Blocks.DRIPSTONE_BLOCK)
                || state.is(Blocks.ANDESITE)
                || state.is(Blocks.TUFF)
                || state.is(Blocks.GRANITE)
                || state.is(Blocks.DIORITE)
                || state.is(Blocks.DIRT)
                || state.is(Blocks.GRAVEL);
    }

    private static boolean isSolidSupportingRock(BlockState state) {
        return isNaturalFloorBlock(state) || state.is(Blocks.BEDROCK) || state.is(Blocks.COBBLESTONE);
    }

    public static boolean isManMadeStructureBlock(BlockState state) {
        if (state.isAir()) return false;
        Block b = state.getBlock();
        return b instanceof BedBlock
                || b instanceof DoorBlock
                || b instanceof FenceBlock
                || b instanceof StairBlock
                || b instanceof SlabBlock
                || state.is(BlockTags.PLANKS)
                || state.is(BlockTags.LOGS)
                || state.is(BlockTags.FENCES)
                || state.is(BlockTags.DOORS)
                || state.is(BlockTags.BEDS)
                || state.is(BlockTags.STAIRS)
                || state.is(BlockTags.SLABS)
                || state.is(Blocks.GLASS_PANE)
                || state.is(Blocks.CHEST)
                || state.is(Blocks.LANTERN)
                || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.MOSSY_COBBLESTONE);
    }
}
