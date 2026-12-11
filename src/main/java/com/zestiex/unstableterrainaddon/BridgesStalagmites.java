package com.zestiex.unstableterrainaddon;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;

/**
 * Generates bottom cavern stalagmites (tall tapered dripstone block cones + vertical pointed dripstone spires)
 * strictly across the bottom floor of Spokelands Bridges while avoiding house footprints and overhead bridges.
 */
public final class BridgesStalagmites {
    private static final int[][] CARDINAL_OFFSETS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIAGONAL_OFFSETS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private BridgesStalagmites() {}

    public static int populate(
            ChunkView chunk,
            long worldSeed,
            CavernFloorScanner scan,
            boolean[][] occupied,
            AddonConfig config) {
        if (!config.stalagmitesEnabled) return 0;

        int minX = chunk.minBlockX();
        int minZ = chunk.minBlockZ();
        int placedColumns = 0;

        // Pass 1: Giant DRIPSTONE_BLOCK stalagmite cones + spires with flanking shoulders and base spurs
        for (int lz = 1; lz < 15; lz++) {
            for (int lx = 1; lx < 15; lx++) {
                if (occupied[lx][lz] || scan.hasFloorStructure[lx][lz]) continue;
                int floorY = scan.floorY[lx][lz];
                int headroom = scan.headroom[lx][lz];
                if (floorY == CavernFloorScanner.NO_FLOOR || headroom < 9) continue;

                long hash = SpokelandsBridgesLocator.mix(worldSeed ^ 0x5354414C4147L, minX + lx, minZ + lz);
                if (SpokelandsBridgesLocator.unit(hash) >= config.largeStalagmiteClusterChance) continue;

                // Leave >= 2 blocks of open air below any overhead bridge or ceiling
                int maxAllowed = headroom - 2;
                int blockHeight = Math.min(5 + (int) ((hash >>> 8) % 9), maxAllowed - 2);
                int spireHeight = Math.min(2 + (int) ((hash >>> 12) % 4), maxAllowed - blockHeight);
                if (blockHeight < 4 || spireHeight < 2) continue;

                anchorFloor(chunk, lx, floorY, lz);
                for (int dy = 1; dy <= blockHeight; dy++) {
                    chunk.setBlock(lx, floorY + dy, lz, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
                }
                placePointedSpire(chunk, lx, floorY + blockHeight + 1, lz, spireHeight);
                occupied[lx][lz] = true;
                placedColumns++;

                // Cardinal shoulder columns anchored down to neighbor floorY
                for (int i = 0; i < CARDINAL_OFFSETS.length; i++) {
                    int nx = lx + CARDINAL_OFFSETS[i][0];
                    int nz = lz + CARDINAL_OFFSETS[i][1];
                    if (occupied[nx][nz] || scan.hasFloorStructure[nx][nz]) continue;
                    int nFloor = scan.floorY[nx][nz];
                    int nHeadroom = scan.headroom[nx][nz];
                    if (nFloor == CavernFloorScanner.NO_FLOOR || Math.abs(nFloor - floorY) > 4 || nHeadroom < 5) {
                        continue;
                    }
                    int shoulderTop = floorY + Math.max(2, Math.min(blockHeight - 2, 2 + (int) ((hash >>> (16 + i * 2)) % 5)));
                    shoulderTop = Math.min(shoulderTop, nFloor + nHeadroom - 3);
                    if (shoulderTop <= nFloor) continue;

                    anchorFloor(chunk, nx, nFloor, nz);
                    for (int y = nFloor + 1; y <= shoulderTop; y++) {
                        chunk.setBlock(nx, y, nz, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
                    }
                    int shoulderSpire = Math.min(1 + (int) ((hash >>> (24 + i)) % 3), (nFloor + nHeadroom - 2) - shoulderTop);
                    if (shoulderSpire >= 1) {
                        placePointedSpire(chunk, nx, shoulderTop + 1, nz, shoulderSpire);
                    }
                    occupied[nx][nz] = true;
                    placedColumns++;
                }

                // Optional diagonal base spurs
                for (int i = 0; i < DIAGONAL_OFFSETS.length; i++) {
                    if (((hash >>> (32 + i)) & 1L) == 0L) continue;
                    int nx = lx + DIAGONAL_OFFSETS[i][0];
                    int nz = lz + DIAGONAL_OFFSETS[i][1];
                    if (nx < 0 || nx >= 16 || nz < 0 || nz >= 16) continue;
                    if (occupied[nx][nz] || scan.hasFloorStructure[nx][nz]) continue;
                    int nFloor = scan.floorY[nx][nz];
                    int nHeadroom = scan.headroom[nx][nz];
                    if (nFloor == CavernFloorScanner.NO_FLOOR || Math.abs(nFloor - floorY) > 3 || nHeadroom < 4) {
                        continue;
                    }
                    int spurTop = Math.min(floorY + 1 + (int) ((hash >>> (40 + i)) & 1L), nFloor + nHeadroom - 3);
                    if (spurTop > nFloor) {
                        anchorFloor(chunk, nx, nFloor, nz);
                        for (int y = nFloor + 1; y <= spurTop; y++) {
                            chunk.setBlock(nx, y, nz, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
                        }
                        int spurSpire = Math.min(1 + (int) ((hash >>> (48 + i)) & 1L), (nFloor + nHeadroom - 2) - spurTop);
                        if (spurSpire >= 1) {
                            placePointedSpire(chunk, nx, spurTop + 1, nz, spurSpire);
                        }
                        occupied[nx][nz] = true;
                        placedColumns++;
                    }
                }
            }
        }

        // Pass 2: Scattered slender pointed dripstone stalagmites across the open bottom floor
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                if (occupied[lx][lz] || scan.hasFloorStructure[lx][lz]) continue;
                int floorY = scan.floorY[lx][lz];
                int headroom = scan.headroom[lx][lz];
                if (floorY == CavernFloorScanner.NO_FLOOR || headroom < 3) continue;

                long hash = SpokelandsBridgesLocator.mix(worldSeed ^ 0x504F494E544544L, minX + lx, minZ + lz);
                if (SpokelandsBridgesLocator.unit(hash) >= config.stalagmiteColumnChance) continue;

                int maxAllowed = headroom - 2;
                int height = Math.min(1 + (int) ((hash >>> 10) % 5), Math.min(5, maxAllowed));
                if (height < 1) continue;

                anchorFloor(chunk, lx, floorY, lz);
                placePointedSpire(chunk, lx, floorY + 1, lz, height);
                placedColumns++;
            }
        }

        if (placedColumns > 0) chunk.markModified();
        return placedColumns;
    }

    private static void anchorFloor(ChunkView chunk, int lx, int floorY, int lz) {
        BlockState current = chunk.getBlock(lx, floorY, lz);
        if (current.is(Blocks.MOSS_BLOCK) || current.is(Blocks.DIRT) || current.is(Blocks.GRAVEL)) {
            chunk.setBlock(lx, floorY, lz, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
        }
    }

    static void placePointedSpire(ChunkView chunk, int lx, int startY, int lz, int height) {
        for (int i = 0; i < height; i++) {
            int y = startY + i;
            if (y > chunk.maxY()) break;
            SpeleothemThickness thickness = thicknessFor(i, height);
            BlockState state = Blocks.POINTED_DRIPSTONE.defaultBlockState()
                    .setValue(BlockStateProperties.VERTICAL_DIRECTION, Direction.UP)
                    .setValue(BlockStateProperties.SPELEOTHEM_THICKNESS, thickness);
            chunk.setBlock(lx, y, lz, state);
        }
    }

    static SpeleothemThickness thicknessFor(int indexFromBottom, int totalHeight) {
        int distFromTip = totalHeight - 1 - indexFromBottom;
        return switch (distFromTip) {
            case 0 -> SpeleothemThickness.TIP;
            case 1 -> SpeleothemThickness.FRUSTUM;
            case 2 -> SpeleothemThickness.MIDDLE;
            default -> SpeleothemThickness.BASE;
        };
    }
}
