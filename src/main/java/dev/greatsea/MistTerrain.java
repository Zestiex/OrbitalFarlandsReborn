package dev.greatsea;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** Freeze terrain water at every elevation, including cave aquifers. */
public final class MistTerrain {
    private MistTerrain() {}

    public static boolean preservesIce(LevelReader view, BlockPos p) {
        var world = view instanceof ServerLevel w ? w : view instanceof WorldGenRegion r ? r.getLevel() : null;
        return world != null && MistRegion.active(world) && MistRegion.contains(p.getX(), p.getZ());
    }

    public static NoiseColumn column(NoiseColumn original, int bottom, int height) {
        BlockState[] states = new BlockState[height];
        for (int i = 0; i < height; i++) {
            states[i] = frozen(original.getBlock(bottom + i));
        }
        return new NoiseColumn(bottom, states);
    }

    public static BlockState frozen(BlockState state) {
        if (state.is(Blocks.WATER) || state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT) ||
                state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS)) {
            return Blocks.ICE.defaultBlockState();
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) {
            return state.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        return state;
    }

    public static ChunkAccess freeze(ChunkAccess chunk, long seed) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        if (!MistRegion.intersects(x0, z0)) return chunk;
        var pos = new BlockPos.MutableBlockPos();
        var sections = chunk.getSections();
        for (int s = 0; s < sections.length; s++) {
            var section = sections[s];
            if (!section.maybeHas(state -> frozen(state) != state)) continue;
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int bx = x0 + x, bz = z0 + z;
                    if (!MistRegion.frost(seed, bx, bz)) continue;
                    for (int y = 0; y < 16; y++) {
                        var old = section.getBlockState(x, y, z);
                        var state = frozen(old);
                        if (state != old) {
                            chunk.setBlockState(pos.set(bx, chunk.getMinY() + s * 16 + y, bz), state, 0);
                        }
                    }
                }
            }
        }
        return chunk;
    }

    public static void finish(ChunkAccess chunk, WorldGenLevel world) {
        if (!MistRegion.intersects(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ())) return;
        freeze(chunk, world.getSeed());
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        var pos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int bx = x0 + x, bz = z0 + z;
                if (!MistRegion.frost(world.getSeed(), bx, bz)) continue;
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                if (y <= chunk.getMinY() || y > chunk.getMaxY()) continue;
                pos.set(bx, y, bz);
                var below = chunk.getBlockState(pos.below());
                if (below.is(Blocks.SNOW) || below.is(Blocks.SNOW_BLOCK)) continue;
                var snow = Blocks.SNOW.defaultBlockState();
                if (chunk.getBlockState(pos).isAir() && snow.canSurvive(world, pos)) {
                    chunk.setBlockState(pos, snow, 0);
                }
            }
        }
    }
}
