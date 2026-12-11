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

    public static CavernFloorScanner scan(ChunkView chunk, int maxBottomFloorY) {
        CavernFloorScanner result = new CavernFloorScanner();
        int minY = chunk.minY();
        int maxY = chunk.maxY();
        int topSearch = Math.min(maxBottomFloorY, maxY - 2);

        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int foundY = NO_FLOOR;
                for (int y = topSearch; y >= minY + 2; y--) {
                    BlockState at = chunk.getBlock(lx, y, lz);
                    if (!isNaturalFloorBlock(at)) continue;
                    if (!chunk.getBlock(lx, y + 1, lz).isAir()) continue;
                    // Require solid ground below so overhead arches/bridges are never mistaken for the cavern floor
                    if (!isSolidSupportingRock(chunk.getBlock(lx, y - 1, lz))
                            || !isSolidSupportingRock(chunk.getBlock(lx, y - 2, lz))) {
                        continue;
                    }
                    foundY = y;
                    break;
                }
                result.floorY[lx][lz] = foundY;
                if (foundY == NO_FLOOR) {
                    result.headroom[lx][lz] = 0;
                    continue;
                }
                int air = 0;
                int limit = Math.min(maxY, foundY + 48);
                for (int y = foundY + 1; y <= limit; y++) {
                    if (chunk.getBlock(lx, y, lz).isAir()) air++;
                    else break;
                }
                result.headroom[lx][lz] = air;

                int structCeiling = Math.min(maxY, foundY + 8);
                for (int y = foundY; y <= structCeiling; y++) {
                    if (isManMadeStructureBlock(chunk.getBlock(lx, y, lz))) {
                        result.hasFloorStructure[lx][lz] = true;
                        break;
                    }
                }
            }
        }
        return result;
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
