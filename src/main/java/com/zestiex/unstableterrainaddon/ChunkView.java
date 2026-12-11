package com.zestiex.unstableterrainaddon;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootTable;

/** Lightweight chunk abstraction allowing direct LevelChunkSection edits in production and fast in-memory testing. */
public interface ChunkView {
    int minY();

    int maxY();

    int minBlockX();

    int minBlockZ();

    BlockState getBlock(int lx, int y, int lz);

    void setBlock(int lx, int y, int lz, BlockState state);

    default void setLitBlock(int lx, int y, int lz, BlockState state) {
        setBlock(lx, y, lz, state);
    }

    default boolean isSectionEmpty(int sectionY) {
        return false;
    }

    default void finish() {}

    default void configureChest(int lx, int y, int lz, ResourceKey<LootTable> lootTable, long seed) {}

    default void configureBed(int lx, int y, int lz) {}

    default void markModified() {}

    static ChunkView of(LevelChunk chunk) {
        return new ChunkView() {
            private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            private final ChunkPos chunkPos = chunk.getPos();
            private final int minX = chunkPos.getMinBlockX();
            private final int minZ = chunkPos.getMinBlockZ();
            private final int minY = chunk.getMinY();
            private final int maxY = chunk.getMaxY();
            private final int minSection = minY >> 4;
            private final LevelChunkSection[] sections = chunk.getSections();
            private final BlockState air = Blocks.AIR.defaultBlockState();
            private final boolean[] wasEmpty = initEmptyFlags(sections);
            private final int[] topY = initTopY();
            private final BlockState[] topState = new BlockState[256];
            private boolean modified;

            private static boolean[] initEmptyFlags(LevelChunkSection[] sections) {
                boolean[] flags = new boolean[sections.length];
                for (int i = 0; i < sections.length; i++) {
                    flags[i] = sections[i].hasOnlyAir();
                }
                return flags;
            }

            private static int[] initTopY() {
                int[] arr = new int[256];
                Arrays.fill(arr, Integer.MIN_VALUE);
                return arr;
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
            public boolean isSectionEmpty(int sectionY) {
                int idx = sectionY - minSection;
                return idx >= 0 && idx < sections.length && sections[idx].hasOnlyAir();
            }

            @Override
            public BlockState getBlock(int lx, int y, int lz) {
                int idx = (y >> 4) - minSection;
                if (idx < 0 || idx >= sections.length) return air;
                LevelChunkSection sec = sections[idx];
                return sec.hasOnlyAir() ? air : sec.getBlockState(lx, y & 15, lz);
            }

            @Override
            public void setBlock(int lx, int y, int lz, BlockState state) {
                int idx = (y >> 4) - minSection;
                if (idx < 0 || idx >= sections.length) return;
                LevelChunkSection sec = sections[idx];
                sec.setBlockState(lx, y & 15, lz, state, true);
                boolean isEmpty = sec.hasOnlyAir();
                if (wasEmpty[idx] != isEmpty) {
                    wasEmpty[idx] = isEmpty;
                    int sectionY = minSection + idx;
                    ChunkSource source = chunk.getLevel().getChunkSource();
                    source.getLightEngine().updateSectionStatus(SectionPos.of(chunkPos, sectionY), isEmpty);
                    source.onSectionEmptinessChanged(chunkPos.x(), sectionY, chunkPos.z(), isEmpty);
                }
                if (!state.isAir()) {
                    int col = (lz << 4) | lx;
                    if (y > topY[col]) {
                        topY[col] = y;
                        topState[col] = state;
                    }
                }
                modified = true;
            }

            @Override
            public void setLitBlock(int lx, int y, int lz, BlockState state) {
                chunk.setBlockState(pos.set(minX + lx, y, minZ + lz), state, 0);
                int idx = (y >> 4) - minSection;
                if (idx >= 0 && idx < sections.length) {
                    wasEmpty[idx] = sections[idx].hasOnlyAir();
                }
                modified = true;
            }

            @Override
            public void finish() {
                if (!modified) return;
                Heightmap worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE);
                Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR);
                Heightmap motionBlocking = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING);
                Heightmap motionBlockingNoLeaves =
                        chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
                for (int col = 0; col < 256; col++) {
                    BlockState state = topState[col];
                    if (state == null) continue;
                    int lx = col & 15;
                    int lz = col >> 4;
                    int y = topY[col];
                    worldSurface.update(lx, y, lz, state);
                    oceanFloor.update(lx, y, lz, state);
                    motionBlocking.update(lx, y, lz, state);
                    motionBlockingNoLeaves.update(lx, y, lz, state);
                    topState[col] = null;
                    topY[col] = Integer.MIN_VALUE;
                }
                chunk.initializeLightSources();
                chunk.markUnsaved();
                modified = false;
            }

            @Override
            public void configureChest(int lx, int y, int lz, ResourceKey<LootTable> lootTable, long seed) {
                if (chunk.getBlockEntity(pos.set(minX + lx, y, minZ + lz), LevelChunk.EntityCreationType.IMMEDIATE)
                        instanceof ChestBlockEntity chest) {
                    chest.setLootTable(lootTable);
                    chest.setLootTableSeed(seed);
                    chest.setChanged();
                }
            }

            @Override
            public void configureBed(int lx, int y, int lz) {
                chunk.getBlockEntity(pos.set(minX + lx, y, minZ + lz), LevelChunk.EntityCreationType.IMMEDIATE);
            }

            @Override
            public void markModified() {
                chunk.markUnsaved();
            }
        };
    }
}
