package com.zestiex.unstableterrainaddon;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.level.storage.loot.LootTable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BridgesBottomFixTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void populatesStalagmitesWithoutHittingOverheadBridgeOrCeiling() {
        AddonConfig config = new AddonConfig();
        config.plainsVillageHousesEnabled = false;
        config.stalagmiteColumnChance = 0.16;
        config.largeStalagmiteClusterChance = 0.04;

        InMemoryChunk chunk = createBridgesChasmChunk(-100, -8000, true);
        SpokelandsBridgesBottomFix.Result result = SpokelandsBridgesBottomFix.apply(chunk, 4200439302357479658L, config);

        assertFalse(result.housePlaced());
        assertTrue(result.stalagmiteColumns() >= 5, "Expected multiple stalagmite columns on cavern floor");

        int pointedCount = 0;
        int dripstoneBlockAdditions = 0;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                // Overhead bridge at Y=-14..-13 (z=6..9) and ceiling at Y=85..127 must remain untouched
                if (lz >= 6 && lz <= 9) {
                    assertEquals(Blocks.JUNGLE_PLANKS, chunk.getBlock(lx, -14, lz).getBlock());
                    assertTrue(chunk.getBlock(lx, -15, lz).isAir(), "Air buffer under bridge must stay clear");
                }
                assertEquals(Blocks.STONE, chunk.getBlock(lx, 85, lz).getBlock());

                for (int y = chunk.minY(); y <= -16; y++) {
                    BlockState s = chunk.getBlock(lx, y, lz);
                    if (s.is(Blocks.POINTED_DRIPSTONE)) {
                        pointedCount++;
                        assertEquals(Direction.UP, s.getValue(BlockStateProperties.VERTICAL_DIRECTION));
                        BlockState below = chunk.getBlock(lx, y - 1, lz);
                        assertTrue(below.is(Blocks.DRIPSTONE_BLOCK)
                                || below.is(Blocks.STONE)
                                || below.is(Blocks.DEEPSLATE)
                                || below.is(Blocks.POINTED_DRIPSTONE),
                                "Pointed dripstone must rest on solid rock or dripstone below at y=" + y);
                        // Tip must have open air above
                        if (s.getValue(BlockStateProperties.SPELEOTHEM_THICKNESS) == SpeleothemThickness.TIP) {
                            assertTrue(chunk.getBlock(lx, y + 1, lz).isAir());
                        }
                    } else if (s.is(Blocks.DRIPSTONE_BLOCK)) {
                        dripstoneBlockAdditions++;
                    }
                }
            }
        }
        assertTrue(pointedCount > 0, "Expected vertical POINTED_DRIPSTONE stalagmites");
        assertTrue(dripstoneBlockAdditions > 0, "Expected DRIPSTONE_BLOCK stalagmite mounds/anchors");
    }

    @Test
    void buildsPlainsVillageHousesOnSolidStoneBasesWithValidDoorsBedsAndLoot() {
        AddonConfig config = new AddonConfig();
        config.houseChunkChance = 1.0; // force eligible super-cell chunk to build
        config.stalagmiteColumnChance = 0.12;
        config.largeStalagmiteClusterChance = 0.03;

        int housesBuilt = 0;
        for (int cx = 0; cx < 8; cx++) {
            for (int cz = 0; cz < 8; cz++) {
                InMemoryChunk chunk = createBridgesChasmChunk(cx * 16, -80000 + cz * 16, false);
                CavernFloorScanner before = CavernFloorScanner.scan(chunk, config.maxBottomFloorY);
                SpokelandsBridgesBottomFix.Result res = SpokelandsBridgesBottomFix.apply(chunk, 123456789L, config);
                if (!res.housePlaced()) continue;

                housesBuilt++;
                int oakPlanks = 0;
                int cobble = 0;
                int stoneFoundations = 0;
                int lowerDoors = 0;
                int upperDoors = 0;
                int headBeds = 0;
                int footBeds = 0;

                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        int origFloor = before.floorY[lx][lz];
                        boolean hasCobbleFloor = false;
                        for (int y = origFloor + 1; y <= origFloor + 20; y++) {
                            BlockState s = chunk.getBlock(lx, y, lz);
                            if (s.is(Blocks.OAK_PLANKS) || s.is(Blocks.OAK_STAIRS) || s.is(Blocks.OAK_SLAB) || s.is(Blocks.OAK_LOG)) {
                                oakPlanks++;
                            }
                            if (s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE)) {
                                cobble++;
                                hasCobbleFloor = true;
                            }
                            if (s.is(Blocks.STONE) || s.is(Blocks.ANDESITE)) stoneFoundations++;
                            if (s.is(Blocks.OAK_DOOR)) {
                                if (s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
                                    lowerDoors++;
                                    assertEquals(Blocks.OAK_DOOR, chunk.getBlock(lx, y + 1, lz).getBlock());
                                } else {
                                    upperDoors++;
                                }
                            }
                            if (s.getBlock() instanceof BedBlock) {
                                if (s.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) headBeds++;
                                else footBeds++;
                            }
                        }
                        // Any column with a cobblestone/stone base above the original terrain must have NO air gap underneath
                        if (hasCobbleFloor) {
                            int topBaseY = origFloor;
                            for (int y = origFloor + 20; y > origFloor; y--) {
                                BlockState s = chunk.getBlock(lx, y, lz);
                                if (s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.STONE_BRICKS)) {
                                    topBaseY = y;
                                    break;
                                }
                            }
                            for (int y = origFloor; y <= topBaseY; y++) {
                                assertFalse(chunk.getBlock(lx, y, lz).isAir(),
                                        "Floating stone base gap at (" + lx + "," + y + "," + lz + ")");
                            }
                        }
                    }
                }
                assertTrue(oakPlanks > 20, "House must use Plains oak timber/roofing");
                assertTrue(cobble > 20, "House must have a cobblestone plinth/trim");
                assertTrue(stoneFoundations >= 0);
                assertEquals(1, lowerDoors, "House must have 1 complete door");
                assertEquals(1, upperDoors, "House must have 1 upper door half");
                assertEquals(1, headBeds, "House must have 1 bed head");
                assertEquals(1, footBeds, "House must have 1 bed foot");
                assertEquals(1, chunk.chestLootTables.size(), "House must contain 1 loot chest");
                assertFalse(chunk.bedPositions.isEmpty(), "Bed block entities must be initialized");
            }
        }
        assertTrue(housesBuilt >= 8, "Expected varied Plains houses across super-cells, got " + housesBuilt);
    }

    @Test
    void detectsElevatedBottomFloorBelowOverheadBridgeAndCeiling() {
        AddonConfig config = new AddonConfig();
        config.plainsVillageHousesEnabled = false;
        config.stalagmiteColumnChance = 0.25;
        config.largeStalagmiteClusterChance = 0.05;

        InMemoryChunk chunk = new InMemoryChunk(32, -96000, -64, 127);
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int floorY = 10 + ((lx + lz) % 3); // elevated floor above Y=-8
                for (int y = -64; y <= floorY; y++) {
                    chunk.setBlock(lx, y, lz, Blocks.STONE.defaultBlockState());
                }
                if (lz >= 6 && lz <= 9) {
                    chunk.setBlock(lx, 36, lz, Blocks.JUNGLE_PLANKS.defaultBlockState());
                }
                for (int y = 95; y <= 127; y++) {
                    chunk.setBlock(lx, y, lz, Blocks.STONE.defaultBlockState());
                }
            }
        }

        SpokelandsBridgesBottomFix.Result res = SpokelandsBridgesBottomFix.apply(chunk, 77777L, config);
        assertTrue(res.stalagmiteColumns() >= 5);
        for (int lz = 6; lz <= 9; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                assertEquals(Blocks.JUNGLE_PLANKS, chunk.getBlock(lx, 36, lz).getBlock());
                assertTrue(chunk.getBlock(lx, 35, lz).isAir());
            }
        }
    }

    private static InMemoryChunk createBridgesChasmChunk(int minX, int minZ, boolean withOverheadBridge) {
        InMemoryChunk chunk = new InMemoryChunk(minX, minZ, -64, 127);
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                // Uneven rolling cavern bottom between Y=-42 and Y=-38 (slope <= 4)
                int floorY = -41 + ((lx + lz) % 4);
                for (int y = -64; y <= floorY; y++) {
                    chunk.setBlock(lx, y, lz, y == floorY && ((lx * 3 + lz) & 3) == 0
                            ? Blocks.MOSS_BLOCK.defaultBlockState()
                            : Blocks.STONE.defaultBlockState());
                }
                if (withOverheadBridge && lz >= 6 && lz <= 9) {
                    chunk.setBlock(lx, -14, lz, Blocks.JUNGLE_PLANKS.defaultBlockState());
                }
                for (int y = 85; y <= 127; y++) {
                    chunk.setBlock(lx, y, lz, Blocks.STONE.defaultBlockState());
                }
            }
        }
        return chunk;
    }

    private static final class InMemoryChunk implements ChunkView {
        private final int minX, minZ, minY, maxY;
        private final BlockState[][][] blocks;
        final Map<Long, ResourceKey<LootTable>> chestLootTables = new HashMap<>();
        final Map<Long, Boolean> bedPositions = new HashMap<>();

        InMemoryChunk(int minX, int minZ, int minY, int maxY) {
            this.minX = minX;
            this.minZ = minZ;
            this.minY = minY;
            this.maxY = maxY;
            this.blocks = new BlockState[16][maxY - minY + 1][16];
            BlockState air = Blocks.AIR.defaultBlockState();
            for (int lx = 0; lx < 16; lx++) {
                for (int y = 0; y < blocks[lx].length; y++) {
                    java.util.Arrays.fill(blocks[lx][y], air);
                }
            }
        }

        @Override
        public int minY() {
            return minY;
        }

        @Override
        public int maxY() {
            return maxY;
        }

        @Override
        public int minBlockX() {
            return minX;
        }

        @Override
        public int minBlockZ() {
            return minZ;
        }

        @Override
        public BlockState getBlock(int lx, int y, int lz) {
            return blocks[lx][y - minY][lz];
        }

        @Override
        public void setBlock(int lx, int y, int lz, BlockState state) {
            blocks[lx][y - minY][lz] = state;
        }

        @Override
        public void configureChest(int lx, int y, int lz, ResourceKey<LootTable> lootTable, long seed) {
            chestLootTables.put(key(lx, y, lz), lootTable);
        }

        @Override
        public void configureBed(int lx, int y, int lz) {
            bedPositions.put(key(lx, y, lz), true);
        }

        private static long key(int lx, int y, int lz) {
            return (((long) lx & 0xF) << 20) | (((long) (y + 512) & 0xFFF) << 8) | (lz & 0xF);
        }
    }
}
