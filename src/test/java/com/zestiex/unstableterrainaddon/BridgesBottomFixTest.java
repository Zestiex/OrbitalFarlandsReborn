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
    void fillsVoidBottomAndKeepsStalagmitesOffHighTowerLedges() {
        AddonConfig config = new AddonConfig();
        config.plainsVillageHousesEnabled = false;
        config.stalagmiteColumnChance = 0.22;
        config.largeStalagmiteClusterChance = 0.05;

        InMemoryChunk chunk = createVoidBridgesChunkWithFloatingTower(-160, -96000, true);
        SpokelandsBridgesBottomFix.Result result = SpokelandsBridgesBottomFix.apply(chunk, 4200439302357479658L, config);

        assertTrue(result.floorFilled());
        assertFalse(result.housePlaced());
        assertTrue(result.stalagmiteColumns() >= 5, "Expected bottom-floor stalagmites");

        int pointedOnBottom = 0;
        int dripstoneBlockAdditions = 0;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                // Zero void allowed at bedrock level
                assertEquals(Blocks.BEDROCK, chunk.getBlock(lx, -64, lz).getBlock());

                int targetY = BridgesBottomFloor.floorY(4200439302357479658L, chunk.minBlockX() + lx, chunk.minBlockZ() + lz, config);
                for (int y = -64; y <= targetY; y++) {
                    assertFalse(chunk.getBlock(lx, y, lz).isAir(), "Void gap left under floor at (" + lx + "," + y + "," + lz + ")");
                }

                // High mossy ledges on the floating tower (Y=10..15) must NEVER receive stalagmites
                for (int y = 0; y <= 20; y++) {
                    assertFalse(chunk.getBlock(lx, y, lz).is(Blocks.POINTED_DRIPSTONE),
                            "Stalagmite leaked onto high tower ledge at (" + lx + "," + y + "," + lz + ")");
                }

                // Overhead bridge at Y=-14 and ceiling at Y=85 must stay untouched
                if (lz >= 10 && lz <= 13) {
                    assertEquals(Blocks.JUNGLE_PLANKS, chunk.getBlock(lx, -14, lz).getBlock());
                    assertTrue(chunk.getBlock(lx, -15, lz).isAir(), "Air buffer under bridge must stay clear");
                }
                assertEquals(Blocks.STONE, chunk.getBlock(lx, 85, lz).getBlock());

                for (int y = targetY + 1; y <= -16; y++) {
                    BlockState s = chunk.getBlock(lx, y, lz);
                    if (s.is(Blocks.POINTED_DRIPSTONE)) {
                        pointedOnBottom++;
                        assertEquals(Direction.UP, s.getValue(BlockStateProperties.VERTICAL_DIRECTION));
                        BlockState below = chunk.getBlock(lx, y - 1, lz);
                        assertTrue(below.is(Blocks.DRIPSTONE_BLOCK)
                                || below.is(Blocks.STONE)
                                || below.is(Blocks.DEEPSLATE)
                                || below.is(Blocks.ANDESITE)
                                || below.is(Blocks.POINTED_DRIPSTONE));
                        if (s.getValue(BlockStateProperties.SPELEOTHEM_THICKNESS) == SpeleothemThickness.TIP) {
                            assertTrue(chunk.getBlock(lx, y + 1, lz).isAir());
                        }
                    } else if (s.is(Blocks.DRIPSTONE_BLOCK) && lx > 6) {
                        dripstoneBlockAdditions++;
                    }
                }
            }
        }
        assertTrue(pointedOnBottom > 0, "Expected vertical POINTED_DRIPSTONE stalagmites on bottom floor");
        assertTrue(dripstoneBlockAdditions > 0, "Expected DRIPSTONE_BLOCK stalagmite mounds on bottom floor");
    }

    @Test
    void buildsPlainsVillageHousesOnSolidStoneBasesOverFilledVoidBottom() {
        AddonConfig config = new AddonConfig();
        config.houseChunkChance = 1.0;
        config.stalagmiteColumnChance = 0.14;
        config.largeStalagmiteClusterChance = 0.03;

        int housesBuilt = 0;
        long seed = 123456789L;
        for (int cx = 0; cx < 8; cx++) {
            for (int cz = 0; cz < 8; cz++) {
                InMemoryChunk chunk = createVoidBridgesChunkWithFloatingTower(cx * 16, -96000 + cz * 16, false);
                SpokelandsBridgesBottomFix.Result res = SpokelandsBridgesBottomFix.apply(chunk, seed, config);
                if (!res.housePlaced()) continue;

                housesBuilt++;
                int oakTimber = 0;
                int cobble = 0;
                int lowerDoors = 0;
                int upperDoors = 0;
                int headBeds = 0;
                int footBeds = 0;

                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        int floorY = BridgesBottomFloor.floorY(seed, chunk.minBlockX() + lx, chunk.minBlockZ() + lz, config);
                        boolean hasCobbleFloor = false;
                        int topBaseY = floorY;
                        for (int y = floorY + 1; y <= floorY + 24; y++) {
                            BlockState s = chunk.getBlock(lx, y, lz);
                            if (s.is(Blocks.OAK_PLANKS) || s.is(Blocks.OAK_STAIRS) || s.is(Blocks.OAK_SLAB) || s.is(Blocks.OAK_LOG)) {
                                oakTimber++;
                            }
                            if (s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.STONE_BRICKS)) {
                                cobble++;
                                hasCobbleFloor = true;
                                topBaseY = Math.max(topBaseY, y);
                            }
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
                        if (hasCobbleFloor) {
                            // Ensure solid stone base reaches all the way from bottom floor up to the base rim without air gaps
                            int checkTop = Math.min(topBaseY, floorY + 8);
                            for (int y = -64; y <= checkTop; y++) {
                                if (y < floorY + 2) {
                                    assertFalse(chunk.getBlock(lx, y, lz).isAir(),
                                            "Void/air gap under stone base at (" + lx + "," + y + "," + lz + ")");
                                }
                            }
                        }
                    }
                }
                assertTrue(oakTimber > 20, "House must use Plains oak timber/roofing");
                assertTrue(cobble > 20, "House must have a cobblestone plinth/trim");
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

    /**
     * Simulates official Unstable Terrain's Spokelands Bridges chasm: open void at Y=-64..84,
     * optional floating dripstone/moss tower at (1..5, -20..45, 1..5), optional overhead bridge,
     * and high cavern ceiling.
     */
    private static InMemoryChunk createVoidBridgesChunkWithFloatingTower(int minX, int minZ, boolean withTowerAndBridge) {
        InMemoryChunk chunk = new InMemoryChunk(minX, minZ, -64, 127);
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                if (withTowerAndBridge && lx >= 1 && lx <= 5 && lz >= 1 && lz <= 5) {
                    for (int y = -20; y <= 45; y++) {
                        chunk.setBlock(lx, y, lz, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
                    }
                    if (lx == 5 && lz == 5) {
                        chunk.setBlock(lx, 10, lz, Blocks.MOSS_BLOCK.defaultBlockState());
                        for (int y = 11; y <= 45; y++) {
                            chunk.setBlock(lx, y, lz, Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                if (withTowerAndBridge && lz >= 10 && lz <= 13) {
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
