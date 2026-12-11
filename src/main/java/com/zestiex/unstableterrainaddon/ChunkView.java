package com.zestiex.unstableterrainaddon;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.loot.LootTable;

/** Lightweight chunk abstraction allowing direct LevelChunk edits in production and fast in-memory testing. */
public interface ChunkView {
    int minY();

    int maxY();

    int minBlockX();

    int minBlockZ();

    BlockState getBlock(int lx, int y, int lz);

    void setBlock(int lx, int y, int lz, BlockState state);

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
                return chunk.getBlockState(pos.set(minX + lx, y, minZ + lz));
            }

            @Override
            public void setBlock(int lx, int y, int lz, BlockState state) {
                chunk.setBlockState(pos.set(minX + lx, y, minZ + lz), state, 0);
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
