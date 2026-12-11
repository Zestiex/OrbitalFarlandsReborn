package dev.greatsea;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;

public final class SeaGeneration {
    private static final Map<ChunkAccess, boolean[]> PRESERVED = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ChunkAccess, int[]> RETAINED_CEILINGS = Collections.synchronizedMap(new WeakHashMap<>());

    private record ShoreSurface(int[] originalTop, int[] sandTop) {}

    private static final Map<ChunkAccess, ShoreSurface> SHORE_SURFACES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Boolean> NATIVE_QUERY = ThreadLocal.withInitial(() -> false);
    private static final ConcurrentHashMap<Long, PositionalRandomFactory> DEEPSLATE = new ConcurrentHashMap<>();

    public static void registerSurface(long seed, RandomState noise) {
        DEEPSLATE.putIfAbsent(seed, noise.getOrCreateRandomFactory(Identifier.withDefaultNamespace("deepslate")));
    }

    public static void clear() {
        DEEPSLATE.clear();
    }

    private SeaGeneration() {}

    public static boolean supported(ChunkGenerator generator) {
        return !NATIVE_QUERY.get() && GreatSea.CONFIG.enabled && UnstableWorldGen.isUnstable(generator);
    }

    public static boolean intersects(ChunkAccess chunk) {
        return SeaTerrain.intersects(GreatSea.CONFIG, chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ());
    }

    public static boolean needsVanilla(ChunkAccess chunk) {
        int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                if (!SeaTerrain.contains(GreatSea.CONFIG, x + dx, z + dz) ||
                        SeaTerrain.shoreDistance(GreatSea.CONFIG, x + dx, z + dz) < GreatSea.CONFIG.beachWidth + GreatSea.CONFIG.coastWaviness) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Vanilla terrain can survive only below the inland preservation ceiling. */
    public static boolean needsVanilla(ChunkAccess chunk, long seed) {
        if (!needsVanilla(chunk)) return false;
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        var c = GreatSea.CONFIG;
        for (int z = sz; z < sz + 16; z++) {
            for (int x = sx; x < sx + 16; x++) {
                if (!SeaTerrain.contains(c, x, z)) return true;
                double d = SeaTerrain.shoreDistance(c, seed, x, z);
                if (d < c.beachWidth && SeaTerrain.height(c, seed, x, z, 64) < c.mainlandPreserveTopY) return true;
            }
        }
        return false;
    }

    public static int height(long seed, int x, int z) {
        return (int) Math.round(SeaTerrain.height(GreatSea.CONFIG, seed, x, z, 64));
    }

    public static <T> T nativeQuery(Supplier<T> query) {
        boolean previous = NATIVE_QUERY.get();
        NATIVE_QUERY.set(true);
        try {
            return query.get();
        } finally {
            NATIVE_QUERY.set(previous);
        }
    }

    /** Native grass/soil/rock painting uses native climate instead of the beach stored in the chunk. */
    public static BiomeManager nativeSurfaceBiomes(BiomeManager access, BiomeSource source, Climate.Sampler sampler) {
        BiomeResolver resolver = source.createResolver(sampler);
        return access.withDifferentSource((x, y, z) -> SeaBiomeContext.nativeBiomeQuery(() -> resolver.getNoiseBiome(x, y, z)));
    }

    public static boolean preservesMainland(ChunkAccess chunk, int x, int z) {
        if (chunk instanceof ImposterProtoChunk wrapper) chunk = wrapper.getWrapped();
        boolean[] columns = PRESERVED.get(chunk);
        if (columns != null) return columns[(z & 15) * 16 + (x & 15)];
        if (chunk instanceof LevelChunk live && live.getLevel() instanceof ServerLevel world) {
            long seed = world.getSeed();
            if (!SeaTerrain.contains(GreatSea.CONFIG, x, z) || SeaTerrain.shoreDistance(GreatSea.CONFIG, seed, x, z) >= GreatSea.CONFIG.beachWidth) return false;
            int sandTop = (int) Math.round(SeaTerrain.height(GreatSea.CONFIG, seed, x, z, 64));
            int y = live.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (; y > sandTop; y--) {
                BlockState state = live.getBlockState(p.set(x, y, z));
                if (state.isSolid() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)) return true;
            }
        }
        return false;
    }

    public static void copyPreserved(ChunkAccess source, ChunkAccess destination) {
        boolean[] columns = PRESERVED.get(source);
        if (columns != null) PRESERVED.put(destination, columns);
        int[] ceilings = RETAINED_CEILINGS.get(source);
        if (ceilings != null) RETAINED_CEILINGS.put(destination, ceilings);
    }

    public static int retainedCeiling(ChunkAccess chunk, int x, int z) {
        if (chunk instanceof ImposterProtoChunk wrapper) chunk = wrapper.getWrapped();
        int[] ceilings = RETAINED_CEILINGS.get(chunk);
        if (ceilings != null) return ceilings[(z & 15) * 16 + (x & 15)];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15); y > GreatSea.CONFIG.mainlandPreserveTopY; y--) {
            BlockState state = chunk.getBlockState(pos.set(x, y, z));
            if (state.isSolid() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)) return y;
        }
        return GreatSea.CONFIG.mainlandPreserveTopY;
    }

    public static boolean fullyManaged(ChunkAccess chunk) {
        int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
        for (int dx : new int[]{0, 15}) {
            for (int dz : new int[]{0, 15}) {
                if (!SeaTerrain.contains(GreatSea.CONFIG, x + dx, z + dz)) return false;
            }
        }
        return true;
    }

    public static BlockState state(long seed, int x, int y, int z, int top, int bottom) {
        SeaConfig c = GreatSea.CONFIG;
        if (y <= bottom + (int) (SeaTerrain.unit(SeaTerrain.hash(seed, x, z)) * 4)) return Blocks.BEDROCK.defaultBlockState();
        if (y > top) return y < c.seaLevel ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
        if (y > top - 8) return Blocks.SAND.defaultBlockState();
        if (y > top - 12) return Blocks.SANDSTONE.defaultBlockState();
        return (y < 0 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState();
    }

    public static ChunkAccess fill(ChunkAccess chunk, long seed, boolean blendVanilla) {
        SeaConfig c = GreatSea.CONFIG;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int startX = chunk.getPos().getMinBlockX(), startZ = chunk.getPos().getMinBlockZ();
        int bottom = chunk.getMinY(), end = bottom + chunk.getHeight();
        boolean direct = !blendVanilla && fullyManaged(chunk);
        if (direct) {
            for (var section : chunk.getSections()) {
                if (!section.hasOnlyAir()) {
                    direct = false;
                    break;
                }
            }
        }
        if (!direct) Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
        var deepslate = direct && needsVanilla(chunk) ? DEEPSLATE.get(seed) : null;
        boolean[] preserved = new boolean[256];
        int[] originalTop = new int[256], sandTop = new int[256], ceilings = new int[256];
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = startX + dx, z = startZ + dz;
                if (!SeaTerrain.contains(c, x, z)) continue;
                int old = blendVanilla ? chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, dx, dz) : 64;
                double distance = SeaTerrain.shoreDistance(c, seed, x, z);
                double floor = distance < c.beachWidth + c.underwaterSlopeWidth ? SeaTerrain.floorBaseline(c) : VanillaOceanTerrain.floorHeight(c, seed, x, z);
                double h = SeaTerrain.height(c, seed, x, z, old, floor);
                int top = (int) Math.round(h);
                boolean beach = distance < c.beachWidth;
                boolean ocean = distance >= c.beachWidth + c.underwaterSlopeWidth;
                boolean gravel = ocean && OceanFloorMaterials.gravel(c, seed, x, z);
                int index = dz * 16 + dx;
                originalTop[index] = beach ? old : Integer.MIN_VALUE;
                sandTop[index] = top;
                ceilings[index] = beach && blendVanilla ? (int) Math.round(MainlandJoin.ceiling(c, old, h)) : top;
                int limit = direct ? Math.min(end, Math.max(c.seaLevel, top + 1)) : end;
                for (int y = bottom; y < limit; y++) {
                    if (beach && blendVanilla && y > top) {
                        if (y <= ceilings[index] && chunk.getBlockState(pos.set(x, y, z)).isSolid()) preserved[index] = true;
                        continue;
                    }
                    BlockState block = beach && y > top ? Blocks.AIR.defaultBlockState() :
                            ocean ? VanillaOceanTerrain.state(c, seed, x, y, z, top, bottom, gravel) : state(seed, x, y, z, top, bottom);
                    if (deepslate != null && y >= 0 && y < 8 && block.is(Blocks.STONE) &&
                            (y == 0 || deepslate.at(x, y, z).nextFloat() < 1 - y / 8.0)) {
                        block = Blocks.DEEPSLATE.defaultBlockState();
                    }
                    if (direct) {
                        if (!block.isAir()) chunk.getSection(chunk.getSectionIndex(y)).setBlockState(dx, y & 15, dz, block, false);
                    } else if (!chunk.getBlockState(pos.set(x, y, z)).equals(block)) {
                        chunk.setBlockState(pos, block, 0);
                    }
                }
            }
        }
        if (direct) {
            Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
            chunk.markUnsaved();
        }
        if (blendVanilla) {
            PRESERVED.put(chunk, preserved);
            RETAINED_CEILINGS.put(chunk, ceilings);
            SHORE_SURFACES.put(chunk, new ShoreSurface(originalTop, sandTop));
        }
        return chunk;
    }

    public static void finishShoreSurface(ChunkAccess chunk) {
        SeaConfig c = GreatSea.CONFIG;
        ShoreSurface shore = SHORE_SURFACES.remove(chunk);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = chunk.getPos().getMinBlockX() + dx, z = chunk.getPos().getMinBlockZ() + dz;
                if (!SeaTerrain.contains(c, x, z)) continue;
                int index = dz * 16 + dx;
                if (shore == null || shore.originalTop()[index] == Integer.MIN_VALUE) continue;
                boolean retained = preservesMainland(chunk, x, z);
                int profile = shore.sandTop()[index], original = shore.originalTop()[index];
                int ceiling = retainedCeiling(chunk, x, z);
                BlockState[] skin = new BlockState[4];
                for (int i = 0; i < skin.length; i++) skin[i] = chunk.getBlockState(p.set(x, original - i, z));
                int exposed = Math.min(ceiling, original);
                while (exposed > profile && !chunk.getBlockState(p.set(x, exposed, z)).isSolid()) exposed--;
                for (int y = Math.max(profile, ceiling) + 1; y < chunk.getMinY() + chunk.getHeight(); y++) {
                    if (!chunk.getBlockState(p.set(x, y, z)).isAir()) chunk.setBlockState(p, Blocks.AIR.defaultBlockState(), 0);
                }
                if (retained && exposed > profile && exposed < original) {
                    for (int i = 0; i < skin.length && exposed - i > profile; i++) {
                        if (skin[i].isSolid()) chunk.setBlockState(p.set(x, exposed - i, z), skin[i], 0);
                    }
                }
                if (retained) continue;
                int top = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, dx, dz);
                for (int i = 0; i < 12; i++) {
                    chunk.setBlockState(p.set(x, top - i, z),
                            (i < 8 ? Blocks.SAND : Blocks.SANDSTONE).defaultBlockState(), 0);
                }
            }
        }
    }
}
