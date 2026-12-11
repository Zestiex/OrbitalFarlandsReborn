package com.zestiex.unstableterrainaddon;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/**
 * Generates authentic Plains village houses seated on full-depth stone bases
 * across the uneven bottom floor of Spokelands Bridges.
 */
public final class PlainsVillageHouseBuilder {
    private enum Archetype {
        SMALL_COTTAGE(7, 7, 6),
        MEDIUM_HOUSE(9, 7, 6),
        LIBRARY(9, 9, 7),
        MASON_HOUSE(9, 7, 6),
        SMITHY_WORKSHOP(11, 8, 6);

        final int wallW;
        final int wallD;
        final int height;

        Archetype(int wallW, int wallD, int height) {
            this.wallW = wallW;
            this.wallD = wallD;
            this.height = height;
        }

        int baseW() {
            return wallW + 2;
        }

        int baseD() {
            return wallD + 2;
        }
    }

    private PlainsVillageHouseBuilder() {}

    /**
     * Attempts to place a Plains village house on a solid stone base in this chunk.
     * Returns a 16x16 occupancy mask (including the stone base and 1-block entry margin) so
     * stalagmites stay clear of the structure.
     */
    public static boolean[][] tryPlace(
            ChunkView chunk, long worldSeed, CavernFloorScanner scan, AddonConfig config) {
        boolean[][] occupied = new boolean[16][16];
        if (!config.plainsVillageHousesEnabled) return occupied;

        int chunkX = Math.floorDiv(chunk.minBlockX(), 16);
        int chunkZ = Math.floorDiv(chunk.minBlockZ(), 16);

        // At most one house per 2x2 chunk super-cell so cottages never crowd each other
        int cellX = Math.floorDiv(chunkX, 2);
        int cellZ = Math.floorDiv(chunkZ, 2);
        long cellHash = SpokelandsBridgesLocator.mix(worldSeed ^ 0x56494C4C414745L, cellX, cellZ);
        int chosenLocalX = (int) (cellHash & 1L);
        int chosenLocalZ = (int) ((cellHash >>> 1) & 1L);
        if (Math.floorMod(chunkX, 2) != chosenLocalX || Math.floorMod(chunkZ, 2) != chosenLocalZ) {
            return occupied;
        }
        if (SpokelandsBridgesLocator.unit(cellHash >>> 2) >= config.houseChunkChance) {
            return occupied;
        }

        long chunkHash = SpokelandsBridgesLocator.mix(worldSeed ^ 0x504C41494E5348L, chunkX, chunkZ);
        Archetype[] all = Archetype.values();
        Archetype type = all[(int) Long.remainderUnsigned(chunkHash, all.length)];
        int rot = (int) ((chunkHash >>> 4) & 3L);

        int rotBaseW = (rot & 1) == 0 ? type.baseW() : type.baseD();
        int rotBaseD = (rot & 1) == 0 ? type.baseD() : type.baseW();

        // Center within 16x16 with >=1 block padding on every side
        int slackX = Math.max(0, 14 - rotBaseW);
        int slackZ = Math.max(0, 14 - rotBaseD);
        int originX = 1 + (slackX == 0 ? 0 : (int) Long.remainderUnsigned(chunkHash >>> 8, slackX + 1));
        int originZ = 1 + (slackZ == 0 ? 0 : (int) Long.remainderUnsigned(chunkHash >>> 12, slackZ + 1));

        int minFloor = Integer.MAX_VALUE;
        int maxFloor = Integer.MIN_VALUE;
        int minHeadroom = Integer.MAX_VALUE;

        for (int dz = 0; dz < rotBaseD; dz++) {
            for (int dx = 0; dx < rotBaseW; dx++) {
                int lx = originX + dx;
                int lz = originZ + dz;
                int fy = scan.floorY[lx][lz];
                if (fy == CavernFloorScanner.NO_FLOOR || scan.hasFloorStructure[lx][lz]) return occupied;
                minFloor = Math.min(minFloor, fy);
                maxFloor = Math.max(maxFloor, fy);
                minHeadroom = Math.min(minHeadroom, fy + scan.headroom[lx][lz]);
            }
        }

        // Reject steep cliffs or insufficient cavern headroom
        if (maxFloor - minFloor > 6) return occupied;
        int baseY = maxFloor + 2;
        int requiredTop = baseY + type.height + 2;
        if (minHeadroom < requiredTop || baseY + type.height > chunk.maxY()) return occupied;
        if ((minHeadroom - baseY) < config.minHeadroomForHouse && type.height + 2 < config.minHeadroomForHouse) {
            return occupied;
        }

        // Verify at least 1 block extra headroom above the baseY across all columns
        for (int dz = 0; dz < rotBaseD; dz++) {
            for (int dx = 0; dx < rotBaseW; dx++) {
                int lx = originX + dx;
                int lz = originZ + dz;
                if (scan.floorY[lx][lz] + scan.headroom[lx][lz] < requiredTop) return occupied;
            }
        }

        // 1. Build solid stone base from cavern floor up to baseY under the entire plinth
        for (int dz = 0; dz < rotBaseD; dz++) {
            for (int dx = 0; dx < rotBaseW; dx++) {
                int lx = originX + dx;
                int lz = originZ + dz;
                boolean perimeter = dx == 0 || dx == rotBaseW - 1 || dz == 0 || dz == rotBaseD - 1;
                int fy = scan.floorY[lx][lz];
                for (int y = fy; y <= baseY; y++) {
                    BlockState mat;
                    if (y == baseY) {
                        mat = perimeter ? stoneRimState(lx, y, lz) : Blocks.COBBLESTONE.defaultBlockState();
                    } else if (perimeter) {
                        mat = stoneFoundationState(worldSeed, lx, y, lz);
                    } else {
                        mat = ((lx + y + lz) & 7) == 0 ? Blocks.ANDESITE.defaultBlockState() : Blocks.STONE.defaultBlockState();
                    }
                    chunk.setBlock(lx, y, lz, mat);
                }
                // Clear interior/plinth headspace before furnishing
                for (int y = baseY + 1; y <= baseY + type.height + 1; y++) {
                    chunk.setBlock(lx, y, lz, Blocks.AIR.defaultBlockState());
                }
            }
        }

        // 2. Place house superstructure rotated cleanly on top of the stone base (wall origin offset by +1,+1 inside plinth)
        LocalWriter writer = new LocalWriter(chunk, originX + 1, originZ + 1, baseY, type.wallW, type.wallD, rot, chunkHash);
        buildArchetype(writer, type);
        addEntryStairway(writer, type, scan, occupied);

        // 3. Mark occupied footprint + 1-block perimeter buffer so stalagmites never block doors or clip eaves
        int minOccX = Math.max(0, originX - 1);
        int maxOccX = Math.min(15, originX + rotBaseW);
        int minOccZ = Math.max(0, originZ - 1);
        int maxOccZ = Math.min(15, originZ + rotBaseD);
        for (int lz = minOccZ; lz <= maxOccZ; lz++) {
            for (int lx = minOccX; lx <= maxOccX; lx++) {
                occupied[lx][lz] = true;
            }
        }
        chunk.markModified();
        return occupied;
    }

    private static BlockState stoneRimState(int lx, int y, int lz) {
        int hash = Math.floorMod(lx * 13 + y * 7 + lz * 19, 10);
        if (hash <= 1) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        if (hash <= 3) return Blocks.STONE_BRICKS.defaultBlockState();
        return Blocks.COBBLESTONE.defaultBlockState();
    }

    private static BlockState stoneFoundationState(long seed, int lx, int y, int lz) {
        double r = SpokelandsBridgesLocator.unit(SpokelandsBridgesLocator.mix(seed, lx * 31L + y, lz));
        if (r < 0.18) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        if (r < 0.34) return Blocks.COBBLESTONE.defaultBlockState();
        if (r < 0.50) return Blocks.ANDESITE.defaultBlockState();
        return Blocks.STONE.defaultBlockState();
    }

    private static void buildArchetype(LocalWriter w, Archetype type) {
        int W = type.wallW;
        int D = type.wallD;
        int doorX = type == Archetype.SMITHY_WORKSHOP ? W - 4 : W / 2;

        if (type == Archetype.SMITHY_WORKSHOP) {
            buildSmithy(w, W, D, doorX);
            return;
        }

        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState logY = Blocks.OAK_LOG.defaultBlockState();
        BlockState glass = Blocks.GLASS_PANE.defaultBlockState();
        BlockState wallMat = type == Archetype.MASON_HOUSE ? Blocks.STONE_BRICKS.defaultBlockState() : planks;

        // Floor inside walls
        for (int u = 1; u < W - 1; u++) {
            for (int v = 1; v < D - 1; v++) {
                w.set(u, 0, v, type == Archetype.MASON_HOUSE ? Blocks.POLISHED_ANDESITE.defaultBlockState() : planks);
            }
        }

        // Walls (dy = 1..3)
        for (int dy = 1; dy <= 3; dy++) {
            for (int u = 0; u < W; u++) {
                for (int v = 0; v < D; v++) {
                    boolean isWall = u == 0 || u == W - 1 || v == 0 || v == D - 1;
                    if (!isWall) continue;
                    boolean corner = (u == 0 || u == W - 1) && (v == 0 || v == D - 1);
                    if (corner) {
                        w.set(u, dy, v, logY);
                        continue;
                    }
                    if (v == 0 && u == doorX && dy <= 2) continue; // doorway
                    boolean window = dy == 2 && !nearCorner(u, v, W, D) && (
                            (v == 0 && Math.abs(u - doorX) >= 2 && (u == 2 || u == W - 3))
                            || (v == D - 1 && (u == 2 || u == W - 3 || u == W / 2))
                            || ((u == 0 || u == W - 1) && (v == 2 || v == D - 3 || v == D / 2))
                    );
                    if (window) {
                        w.set(u, dy, v, glass);
                    } else if (dy == 1) {
                        w.set(u, dy, v, cobble);
                    } else {
                        w.set(u, dy, v, wallMat);
                    }
                }
            }
        }

        // Gable roof along Z-axis (ridge runs front-to-back or side-to-side; use ridge along X so front gable faces -Z)
        int roofPeak = (D + 1) / 2;
        for (int dy = 0; dy < roofPeak; dy++) {
            int roofY = 4 + dy;
            int minV = dy;
            int maxV = D - 1 - dy;
            if (minV > maxV) break;
            for (int u = 0; u < W; u++) {
                boolean gable = (u == 0 || u == W - 1);
                if (minV == maxV) {
                    w.set(u, roofY, minV, Blocks.OAK_SLAB.defaultBlockState());
                } else {
                    w.setStairs(u, roofY, minV, Blocks.OAK_STAIRS, Direction.SOUTH);
                    w.setStairs(u, roofY, maxV, Blocks.OAK_STAIRS, Direction.NORTH);
                    if (gable) {
                        for (int v = minV + 1; v < maxV; v++) {
                            w.set(u, roofY, v, planks);
                        }
                    }
                }
            }
        }

        // Doorway & porch torch directly above doorway
        w.setDoor(doorX, 1, 0, Direction.SOUTH);
        w.setWallTorch(doorX, 3, -1, Direction.NORTH);

        // Interior lighting & furnishings
        w.setWallTorch(1, 3, D / 2, Direction.EAST);
        w.setWallTorch(W - 2, 3, D / 2, Direction.WEST);

        Block bedBlock = switch (type) {
            case LIBRARY -> Blocks.BED.red();
            case MASON_HOUSE -> Blocks.BED.yellow();
            default -> Blocks.BED.white();
        };
        w.setBed(1, 1, D - 2, Direction.WEST, bedBlock);
        w.set(W - 2, 1, D - 2, Blocks.CRAFTING_TABLE.defaultBlockState());

        ResourceKey<LootTable> loot = switch (type) {
            case MASON_HOUSE -> BuiltInLootTables.VILLAGE_MASON;
            default -> BuiltInLootTables.VILLAGE_PLAINS_HOUSE;
        };
        w.setChest(W - 2, 1, 1, Direction.WEST, loot);

        if (type == Archetype.MEDIUM_HOUSE || type == Archetype.MASON_HOUSE) {
            w.setFurnace(1, 1, 1, Direction.SOUTH, Blocks.FURNACE);
        }
        if (type == Archetype.MASON_HOUSE) {
            w.setHorizontal(2, 1, 1, Blocks.STONECUTTER, Direction.SOUTH);
        }
        if (type == Archetype.LIBRARY) {
            for (int v = 2; v <= D - 3; v++) {
                w.set(1, 1, v, Blocks.BOOKSHELF.defaultBlockState());
                w.set(1, 2, v, Blocks.BOOKSHELF.defaultBlockState());
                w.set(W - 2, 1, v, Blocks.BOOKSHELF.defaultBlockState());
                w.set(W - 2, 2, v, Blocks.BOOKSHELF.defaultBlockState());
            }
            w.setHorizontal(W / 2, 1, D - 2, Blocks.LECTERN, Direction.NORTH);
        }
    }

    private static void buildSmithy(LocalWriter w, int W, int D, int doorX) {
        int roomMinU = 4;
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState logY = Blocks.OAK_LOG.defaultBlockState();
        BlockState slabTop = Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);

        // Porch floor (u = 0..roomMinU) and room floor (u = roomMinU..W-1)
        for (int u = 0; u < W; u++) {
            for (int v = 0; v < D; v++) {
                if (u < roomMinU) w.set(u, 0, v, cobble);
                else if (u > roomMinU && u < W - 1 && v > 0 && v < D - 1) w.set(u, 0, v, planks);
            }
        }

        // Open forge porch (u = 0..roomMinU-1) with oak fence railing, corner log pillars, furnace & cauldron
        for (int v = 0; v < D; v++) {
            w.set(0, 1, v, (v == 0 || v == D - 1) ? logY : Blocks.OAK_FENCE.defaultBlockState());
        }
        for (int u = 1; u < roomMinU; u++) {
            w.set(u, 1, D - 1, Blocks.OAK_FENCE.defaultBlockState());
            if (u >= 2) w.set(u, 1, 0, Blocks.OAK_FENCE.defaultBlockState());
        }
        for (int dy = 2; dy <= 3; dy++) {
            w.set(0, dy, 0, logY);
            w.set(0, dy, D - 1, logY);
        }
        w.set(1, 1, D - 2, cobble);
        w.set(1, 2, D - 2, cobble);
        w.setFurnace(2, 1, D - 2, Direction.NORTH, Blocks.BLAST_FURNACE);
        w.set(2, 2, D - 2, cobble);
        w.set(1, 1, D - 3, Blocks.CAULDRON.defaultBlockState());
        w.set(3, 1, D - 2, slabTop);

        // Enclosed workshop room (u = roomMinU..W-1, v = 0..D-1)
        for (int dy = 1; dy <= 3; dy++) {
            for (int u = roomMinU; u < W; u++) {
                for (int v = 0; v < D; v++) {
                    boolean wall = u == roomMinU || u == W - 1 || v == 0 || v == D - 1;
                    if (!wall) continue;
                    boolean corner = (u == roomMinU || u == W - 1) && (v == 0 || v == D - 1);
                    if (corner) {
                        w.set(u, dy, v, logY);
                    } else if (v == 0 && u == doorX && dy <= 2) {
                        // door opening
                    } else if (dy == 2 && (u == W - 1 || v == D - 1) && (v == D / 2 || u == roomMinU + 3)) {
                        w.set(u, dy, v, Blocks.GLASS_PANE.defaultBlockState());
                    } else {
                        w.set(u, dy, v, dy == 1 ? cobble : planks);
                    }
                }
            }
        }

        // Flat/stepped stone-rimmed roof spanning porch & workshop
        for (int u = 0; u < W; u++) {
            for (int v = 0; v < D; v++) {
                boolean rim = u == 0 || u == W - 1 || v == 0 || v == D - 1;
                w.set(u, 4, v, rim ? Blocks.COBBLESTONE_SLAB.defaultBlockState() : planks);
                if (!rim && u >= roomMinU + 1 && u <= W - 2 && v >= 1 && v <= D - 2) {
                    w.set(u, 5, v, Blocks.OAK_SLAB.defaultBlockState());
                }
            }
        }

        w.setDoor(doorX, 1, 0, Direction.SOUTH);
        w.setWallTorch(doorX, 3, -1, Direction.NORTH);
        w.setWallTorch(roomMinU + 1, 3, D / 2, Direction.EAST);
        w.setWallTorch(W - 2, 3, D / 2, Direction.WEST);
        w.setBed(roomMinU + 1, 1, D - 2, Direction.WEST, Blocks.BED.red());
        w.set(W - 2, 1, D - 2, Blocks.CRAFTING_TABLE.defaultBlockState());
        w.setChest(W - 2, 1, 1, Direction.WEST, BuiltInLootTables.VILLAGE_WEAPONSMITH);
    }

    private static void addEntryStairway(LocalWriter w, Archetype type, CavernFloorScanner scan, boolean[][] occupied) {
        int doorU = type == Archetype.SMITHY_WORKSHOP ? type.wallW - 4 : type.wallW / 2;
        for (int step = 1; step <= 2; step++) {
            int entryV = -step;
            int[] world = w.transform(doorU, entryV);
            int lx = world[0], lz = world[1];
            if (lx < 0 || lx >= 16 || lz < 0 || lz >= 16) break;
            int fy = scan.floorY[lx][lz];
            int stairY = w.baseY - step + 1;
            if (fy == CavernFloorScanner.NO_FLOOR || stairY <= fy) break;
            for (int y = fy; y < stairY; y++) {
                w.chunk.setBlock(lx, y, lz, Blocks.COBBLESTONE.defaultBlockState());
            }
            w.setStairs(doorU, -step + 1, entryV, Blocks.COBBLESTONE_STAIRS, Direction.SOUTH);
            occupied[lx][lz] = true;
        }
    }

    private static boolean nearCorner(int u, int v, int W, int D) {
        return (u <= 1 || u >= W - 2) && (v <= 1 || v >= D - 2);
    }

    private static final class LocalWriter {
        final ChunkView chunk;
        final int originX;
        final int originZ;
        final int baseY;
        final int w;
        final int d;
        final int rot;
        final long seed;

        LocalWriter(ChunkView chunk, int originX, int originZ, int baseY, int w, int d, int rot, long seed) {
            this.chunk = chunk;
            this.originX = originX;
            this.originZ = originZ;
            this.baseY = baseY;
            this.w = w;
            this.d = d;
            this.rot = rot;
            this.seed = seed;
        }

        int[] transform(int u, int v) {
            return switch (rot) {
                case 1 -> new int[]{originX + (d - 1 - v), originZ + u};
                case 2 -> new int[]{originX + (w - 1 - u), originZ + (d - 1 - v)};
                case 3 -> new int[]{originX + v, originZ + (w - 1 - u)};
                default -> new int[]{originX + u, originZ + v};
            };
        }

        Direction rotateDir(Direction local) {
            Direction out = local;
            for (int i = 0; i < rot; i++) out = out.getClockWise();
            return out;
        }

        void set(int u, int dy, int v, BlockState state) {
            int[] p = transform(u, v);
            int lx = p[0], lz = p[1], y = baseY + dy;
            if (lx < 0 || lx >= 16 || lz < 0 || lz >= 16 || y < chunk.minY() || y > chunk.maxY()) return;
            chunk.setBlock(lx, y, lz, state);
        }

        void setStairs(int u, int dy, int v, net.minecraft.world.level.block.Block stairs, Direction facing) {
            set(u, dy, v, stairs.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, rotateDir(facing)));
        }

        void setHorizontal(int u, int dy, int v, net.minecraft.world.level.block.Block block, Direction facing) {
            set(u, dy, v, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, rotateDir(facing)));
        }

        void setWallTorch(int u, int dy, int v, Direction facing) {
            int[] p = transform(u, v);
            int lx = p[0], lz = p[1], y = baseY + dy;
            if (lx < 0 || lx >= 16 || lz < 0 || lz >= 16 || y < chunk.minY() || y > chunk.maxY()) return;
            chunk.setLitBlock(lx, y, lz, Blocks.WALL_TORCH.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, rotateDir(facing)));
        }

        void setFurnace(int u, int dy, int v, Direction facing, net.minecraft.world.level.block.Block furnace) {
            set(u, dy, v, furnace.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, rotateDir(facing)));
        }

        void setDoor(int u, int dy, int v, Direction facing) {
            Direction dir = rotateDir(facing);
            set(u, dy, v, Blocks.OAK_DOOR.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, dir)
                    .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
            set(u, dy + 1, v, Blocks.OAK_DOOR.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, dir)
                    .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        }

        void setBed(int headU, int dy, int headV, Direction facing, net.minecraft.world.level.block.Block bed) {
            Direction dir = rotateDir(facing);
            // Foot sits 1 block behind the head (opposite facing)
            int footU = headU - facing.getStepX();
            int footV = headV - facing.getStepZ();
            set(headU, dy, headV, bed.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, dir)
                    .setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
            set(footU, dy, footV, bed.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, dir)
                    .setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
            int[] hp = transform(headU, headV);
            int[] fp = transform(footU, footV);
            if (hp[0] >= 0 && hp[0] < 16 && hp[1] >= 0 && hp[1] < 16) chunk.configureBed(hp[0], baseY + dy, hp[1]);
            if (fp[0] >= 0 && fp[0] < 16 && fp[1] >= 0 && fp[1] < 16) chunk.configureBed(fp[0], baseY + dy, fp[1]);
        }

        void setChest(int u, int dy, int v, Direction facing, ResourceKey<LootTable> lootTable) {
            set(u, dy, v, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, rotateDir(facing)));
            int[] p = transform(u, v);
            if (p[0] >= 0 && p[0] < 16 && p[1] >= 0 && p[1] < 16) {
                chunk.configureChest(p[0], baseY + dy, p[1], lootTable, seed ^ 0x4348455354L);
            }
        }
    }
}
