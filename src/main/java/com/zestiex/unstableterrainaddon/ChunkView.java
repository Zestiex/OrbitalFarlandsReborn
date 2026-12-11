package com.zestiex.unstableterrainaddon;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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

    default void updateHeightmap(int lx, int y, int lz, BlockState state) {}

    default void configureChest(int lx, int y, int lz, ResourceKey<LootTable> lootTable, long seed) {}

    default void configureBed(int lx, int y, int lz) {}

    default void markModified() {}

    static ChunkView of(LevelChunk chunk) {
        return new ChunkView() {
            private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            private final int minX = chunk.getPos().getMinBlockX();
            private final int minZ = chunk.getPos().getMinBlockZ();
            private final int minY = chunk.getMinY();
            private final int maxY = chunk.getMaxY();
            private final int minSection = minY >> 4;
            private final LevelChunkSection[] sections = chunk.getSections();
            private final BlockState air = Blocks.AIR.defaultBlockState();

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
                sections[idx].setBlockState(lx, y & 15, lz, state, false);
            }

            @Override
            public void setLitBlock(int lx, int y, int lz, BlockState state) {
                chunk.setBlockState(pos.set(minX + lx, y, minZ + lz), state, 0);
            }

            @Override
            public void updateHeightmap(int lx, int y, int lz, BlockState state) {
                chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).update(lx, y, lz, state);
                chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR).update(lx, y, lz, state);
                chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING).update(lx, y, lz, state);
                chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES).update(lx, y, lz, state);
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
