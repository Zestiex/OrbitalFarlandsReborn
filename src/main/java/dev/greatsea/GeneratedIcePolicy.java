package dev.greatsea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Removes generated ice without changing snow, placed blocks, or ordinary world presets. */
public final class GeneratedIcePolicy {
    public enum Replacement { KEEP, AIR, WATER, STONE, DEEPSLATE }

    private GeneratedIcePolicy() {}

    public static boolean isIce(BlockState state) {
        return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) ||
                state.is(Blocks.BLUE_ICE) || state.is(Blocks.FROSTED_ICE);
    }

    public static boolean isIce(String id) {
        return switch (id) {
            case "minecraft:ice", "minecraft:packed_ice", "minecraft:blue_ice", "minecraft:frosted_ice" -> true;
            default -> false;
        };
    }

    public static Replacement replacement(String id, boolean unstable, boolean generation, boolean ocean, boolean water, int y, int seaLevel) {
        if (!unstable || !generation || !isIce(id)) return Replacement.KEEP;
        if (ocean) return y < seaLevel ? Replacement.WATER : Replacement.AIR;
        if (water) return Replacement.WATER;
        return y < 0 ? Replacement.DEEPSLATE : Replacement.STONE;
    }

    public static boolean ocean(Holder<Biome> biome) {
        return biome.is(Biomes.WARM_OCEAN) || biome.is(Biomes.LUKEWARM_OCEAN) ||
                biome.is(Biomes.DEEP_LUKEWARM_OCEAN) || biome.is(Biomes.OCEAN) ||
                biome.is(Biomes.DEEP_OCEAN) || biome.is(Biomes.COLD_OCEAN) ||
                biome.is(Biomes.DEEP_COLD_OCEAN) || biome.is(Biomes.FROZEN_OCEAN) ||
                biome.is(Biomes.DEEP_FROZEN_OCEAN);
    }

    public static boolean supported(LevelReader view) {
        ServerLevel world = view instanceof ServerLevel server ? server : view instanceof WorldGenRegion region ? region.getLevel() : null;
        return world != null && UnstableMobSpawns.supported(world);
    }

    public static BlockState generated(BlockState state, boolean underwater, int y) {
        if (!isIce(state)) return state;
        return underwater ? Blocks.WATER.defaultBlockState() : (y < 0 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState();
    }

    public static BlockState generated(BlockState state, boolean ocean, boolean water, int y, int seaLevel) {
        if (!isIce(state)) return state;
        if (ocean) return (y < seaLevel ? Blocks.WATER : Blocks.AIR).defaultBlockState();
        return generated(state, water, y);
    }

    /** Feature writes are evaluated against their region, never a not-yet-registered server chunk. */
    public static BlockState generated(WorldGenRegion region, BlockPos pos, BlockState state) {
        if (MistRegion.active(region.getLevel()) && MistRegion.frost(region.getSeed(), pos.getX(), pos.getZ())) {
            return MistTerrain.frozen(state);
        }
        if (!isIce(state) || !supported(region) || !region.ensureCanWrite(pos)) return state;
        ServerLevel world = region.getLevel();
        var chunk = region.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        boolean ocean = ocean(chunk.getNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2));
        int seaLevel = world.dimension().equals(Level.OVERWORLD) && SeaTerrain.contains(GreatSea.CONFIG, pos.getX(), pos.getZ())
                ? GreatSea.CONFIG.seaLevel : region.getSeaLevel();
        return generated(state, ocean, region.getFluidState(pos).is(FluidTags.WATER), pos.getY(), seaLevel);
    }

    public static void cleanGenerated(ServerLevel world, LevelChunk chunk) {
        if (!UnstableMobSpawns.supported(world)) return;
        var sections = chunk.getSections();
        var pos = new BlockPos.MutableBlockPos();
        for (int index = 0; index < sections.length; index++) {
            var section = sections[index];
            if (!section.maybeHas(GeneratedIcePolicy::isIce)) continue;
            int bottom = chunk.getMinY() + index * 16;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        var state = section.getBlockState(x, y, z);
                        if (!isIce(state)) continue;
                        int bx = chunk.getPos().getMinBlockX() + x, bz = chunk.getPos().getMinBlockZ() + z, by = bottom + y;
                        pos.set(bx, by, bz);
                        if (MistRegion.active(world) && MistRegion.contains(bx, bz)) continue;
                        boolean ocean = ocean(chunk.getNoiseBiome(bx >> 2, by >> 2, bz >> 2));
                        boolean water = by > chunk.getMinY() && chunk.getFluidState(pos.below()).is(FluidTags.WATER);
                        int seaLevel = world.dimension().equals(Level.OVERWORLD) && SeaTerrain.contains(GreatSea.CONFIG, bx, bz)
                                ? GreatSea.CONFIG.seaLevel : world.getSeaLevel();
                        chunk.setBlockState(pos, generated(state, ocean, water, by, seaLevel), 0);
                    }
                }
            }
        }
    }
}
